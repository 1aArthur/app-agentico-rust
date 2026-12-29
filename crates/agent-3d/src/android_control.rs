//! Ponte enxuta entre os controles do shell Android e o loop Bevy.
//!
//! `MainActivity` só encaminha IDs allowlisted. Esta fila é limitada para que
//! uma sequência de broadcasts nunca cresça sem limite; o Update do Bevy
//! consome comandos e atualiza o estado visual. O executor de tarefas ainda
//! não está ligado, então receber um comando não significa executar/parar uma
//! tarefa real.

#[cfg(any(target_os = "android", test))]
use std::collections::VecDeque;
#[cfg(any(target_os = "android", test))]
use agent_core::overlay::{transition, OverlayEvent};
#[cfg(any(target_os = "android", test))]
use crate::state::UiModel;

#[cfg(target_os = "android")]
use std::sync::{Mutex, OnceLock};
#[cfg(target_os = "android")]
use bevy::prelude::{App, Plugin, ResMut, Update};

#[cfg(any(target_os = "android", test))]
const MAX_PENDING_CONTROLS: usize = 32;

#[cfg(any(target_os = "android", test))]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AndroidControlCommand {
    Pause,
    StopCurrentStep,
    CancelTask,
}

#[cfg(any(target_os = "android", test))]
impl AndroidControlCommand {
    fn from_wire(action: &str) -> Option<Self> {
        match action {
            "task.pause" => Some(Self::Pause),
            "task.stop_tap" => Some(Self::StopCurrentStep),
            "task.cancel" => Some(Self::CancelTask),
            _ => None,
        }
    }

    fn overlay_event(self) -> OverlayEvent {
        match self {
            Self::Pause | Self::StopCurrentStep => OverlayEvent::Pause,
            Self::CancelTask => OverlayEvent::Cancel,
        }
    }
}

#[cfg(target_os = "android")]
fn pending_controls() -> &'static Mutex<VecDeque<AndroidControlCommand>> {
    static PENDING: OnceLock<Mutex<VecDeque<AndroidControlCommand>>> = OnceLock::new();
    PENDING.get_or_init(|| Mutex::new(VecDeque::with_capacity(MAX_PENDING_CONTROLS)))
}

#[cfg(any(target_os = "android", test))]
fn push_bounded(
    queue: &mut VecDeque<AndroidControlCommand>,
    command: AndroidControlCommand,
) -> bool {
    if queue.len() >= MAX_PENDING_CONTROLS {
        return false;
    }
    queue.push_back(command);
    true
}

#[cfg(target_os = "android")]
fn enqueue_wire_action(action: &str) -> bool {
    let Some(command) = AndroidControlCommand::from_wire(action) else {
        return false;
    };
    let Ok(mut queue) = pending_controls().lock() else {
        return false;
    };
    push_bounded(&mut queue, command)
}

#[cfg(target_os = "android")]
fn drain_pending_controls() -> Vec<AndroidControlCommand> {
    let Ok(mut queue) = pending_controls().lock() else {
        return Vec::new();
    };
    queue.drain(..).collect()
}

#[cfg(any(target_os = "android", test))]
fn apply_control(model: &mut UiModel, command: AndroidControlCommand) {
    model.overlay_state = transition(model.overlay_state, command.overlay_event());
}

#[cfg(target_os = "android")]
pub struct AndroidControlPlugin;

#[cfg(target_os = "android")]
impl Plugin for AndroidControlPlugin {
    fn build(&self, app: &mut App) {
        app.add_systems(Update, apply_pending_android_controls);
    }
}

#[cfg(target_os = "android")]
fn apply_pending_android_controls(mut model: ResMut<UiModel>) {
    for command in drain_pending_controls() {
        apply_control(&mut model, command);
    }
}

/// JNI callback matching `MainActivity.nativeControl(String): Boolean`.
/// Returns true only when a known action has been accepted into the bounded
/// queue; it does not claim that an execution engine already performed it.
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_br_com_cue_agentico_MainActivity_nativeControl<'local>(
    mut env: jni::EnvUnowned<'local>,
    _class: jni::objects::JClass<'local>,
    action: jni::objects::JString<'local>,
) -> jni::sys::jboolean {
    let outcome = env.with_env(|env| -> jni::errors::Result<jni::sys::jboolean> {
        let Ok(action) = action.try_to_string(env) else {
            return Ok(jni::sys::JNI_FALSE);
        };
        Ok(if enqueue_wire_action(&action) {
            jni::sys::JNI_TRUE
        } else {
            jni::sys::JNI_FALSE
        })
    });
    outcome.resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

#[cfg(test)]
mod tests {
    use super::*;
    use agent_core::overlay::OverlayState;

    #[test]
    fn accepts_only_the_three_shell_control_ids() {
        assert_eq!(
            AndroidControlCommand::from_wire("task.pause"),
            Some(AndroidControlCommand::Pause)
        );
        assert_eq!(
            AndroidControlCommand::from_wire("task.stop_tap"),
            Some(AndroidControlCommand::StopCurrentStep)
        );
        assert_eq!(
            AndroidControlCommand::from_wire("task.cancel"),
            Some(AndroidControlCommand::CancelTask)
        );
        assert_eq!(AndroidControlCommand::from_wire("task.resume"), None);
        assert_eq!(AndroidControlCommand::from_wire("cancel"), None);
        assert_eq!(AndroidControlCommand::from_wire(""), None);
    }

    #[test]
    fn queue_rejects_new_commands_after_capacity_without_growing() {
        let mut queue = VecDeque::new();
        for _ in 0..MAX_PENDING_CONTROLS {
            assert!(push_bounded(&mut queue, AndroidControlCommand::Pause));
        }
        assert_eq!(queue.len(), MAX_PENDING_CONTROLS);
        assert!(!push_bounded(&mut queue, AndroidControlCommand::CancelTask));
        assert_eq!(queue.len(), MAX_PENDING_CONTROLS);
    }

    #[test]
    fn pause_and_stop_preserve_the_queue_while_cancel_is_terminal() {
        let mut model = UiModel {
            overlay_state: OverlayState::Executing,
            ..UiModel::default()
        };

        apply_control(&mut model, AndroidControlCommand::Pause);
        assert_eq!(model.overlay_state, OverlayState::Paused);

        model.overlay_state = OverlayState::Executing;
        apply_control(&mut model, AndroidControlCommand::StopCurrentStep);
        assert_eq!(model.overlay_state, OverlayState::Paused);

        model.overlay_state = OverlayState::Executing;
        apply_control(&mut model, AndroidControlCommand::CancelTask);
        assert_eq!(model.overlay_state, OverlayState::Cancelled);
    }
}
