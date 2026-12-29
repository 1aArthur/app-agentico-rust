//! Camada visual 3D realista (Bevy) sobre o `agent-core`.
//!
//! O que esta camada é — e o que ela NÃO é:
//! - É a cena/UI 3D das 3 zonas (painéis com profundidade, materiais PBR,
//!   luz/sombra coerentes, borda de luz branca periférica como elemento 3D,
//!   botões e ícones 3D com relevo por estado), compilável e testável aqui.
//! - NÃO é o overlay Android real: sobrepor outros apps exige o shell
//!   Kotlin (`SYSTEM_ALERT_WINDOW` + `WindowManager`) ligado por JNI — ver
//!   `/android`. Esta camada consome o estado do núcleo e nunca captura tela.
//! - Trava visual da Legal vale aqui: 3D maior/mais efeito não amplia a
//!   interceptação, não cobre o centro, sem flash/estroboscópio/brilho
//!   excessivo; reduzir movimento vence sempre (cena estática).

pub mod buttons3d;
pub mod icons3d;
#[cfg(any(target_os = "android", test))]
pub mod android_control;
pub mod scene;
pub mod state;

pub use scene::{build_app, spawn_scene};
pub use state::{UiModel, UiState3d};

/// Bevy 0.15's GameActivity entrypoint. The proc macro exports `android_main`
/// and installs the `AndroidApp` required by winit and Android asset loading.
#[cfg(target_os = "android")]
use bevy::prelude::bevy_main;

#[cfg(target_os = "android")]
#[bevy_main]
pub fn main() {
    use bevy::winit::WinitSettings;

    let mut app = build_app(UiModel::default());
    app.insert_resource(WinitSettings::mobile()).run();
}
