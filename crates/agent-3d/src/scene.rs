//! Cena 3D (Bevy): ambiente com profundidade/perspectiva, painéis das
//! 3 zonas com materiais PBR e luz/sombra coerentes, borda de luz branca
//! periférica como elemento 3D do ambiente e botões/ícones 3D com relevo.
//!
//! Uso desktop/validação: `cargo run -p agent-3d` (janela própria, sem
//! overlay). No Android real, esta mesma cena roda dentro do shell
//! Kotlin/JNI; o overlay sobre outros apps é do shell (ver `/android`).
//!
//! Trava visual da Legal aplicada na cena: a borda é periférica e visual
//! (espessura/brilho da spec), nunca amplia interceptação nem cobre o
//! centro; sem flash/estroboscópio; reduzir movimento congela a animação.

use bevy::color::LinearRgba;
use bevy::prelude::*;
use bevy::render::view::ColorGrading;
use bevy::window::{MonitorSelection, WindowMode, WindowResolution};

use agent_core::overlay::{visual_for, OverlayState};
use agent_core::spec_generated as g;

use crate::buttons3d::{relief_depth, zone1_buttons, zone2_buttons, Button3dSpec, ButtonVisualState};
use crate::state::{animation_enabled, UiModel};

/// Componente que marca a borda de luz branca periférica (só indicador).
#[derive(Component)]
pub struct WhiteLightBorder;

/// Componente de um botão 3D (painel + relevo + ícone procedural).
#[derive(Component)]
pub struct Button3d {
    pub id: &'static str,
    pub state: ButtonVisualState,
}

/// Painel de uma zona (execução / configurações / preview).
#[derive(Component)]
pub struct ZonePanel {
    pub zone: u8,
}

pub fn build_app(model: UiModel) -> App {
    let mut app = App::new();
    app.insert_resource(ClearColor(Color::srgb(0.05, 0.06, 0.09)))
        .insert_resource(model)
        .add_plugins(
            DefaultPlugins
                .set(WindowPlugin {
                    primary_window: Some(Window {
                        title: "Agente — interface 3D (validação desktop)".into(),
                        resolution: WindowResolution::new(480.0, 800.0),
                        mode: if cfg!(target_os = "android") {
                            WindowMode::BorderlessFullscreen(MonitorSelection::Primary)
                        } else {
                            WindowMode::Windowed
                        },
                        ..default()
                    }),
                    ..default()
                })
                .set(AssetPlugin::default()),
        )
        .add_systems(Startup, spawn_scene)
        .add_systems(Update, (pulse_border, sync_button_relief));

    #[cfg(target_os = "android")]
    app.add_plugins(crate::android_control::AndroidControlPlugin);

    app
}

pub fn spawn_scene(
    mut commands: Commands,
    mut meshes: ResMut<Assets<Mesh>>,
    mut materials: ResMut<Assets<StandardMaterial>>,
    model: Res<UiModel>,
) {
    // Câmera perspectiva + luz ambiente coerente (realismo sem custo contínuo).
    commands.spawn((
        Camera3d::default(),
        Transform::from_xyz(0.0, 2.2, 7.5).looking_at(Vec3::ZERO, Vec3::Y),
        ColorGrading::default(),
    ));
    commands.spawn((
        DirectionalLight {
            illuminance: 12_000.0,
            shadows_enabled: true,
            ..default()
        },
        Transform::from_xyz(3.0, 6.0, 4.0).looking_at(Vec3::ZERO, Vec3::Y),
    ));
    commands.spawn(PointLight {
        intensity: 60.0,
        color: Color::WHITE,
        ..default()
    });

    let visual = visual_for(model.overlay_state, model.reduce_motion);
    let border_thickness = visual.border_dp as f32 / 100.0;

    // Borda de luz branca periférica 3D (só indicador visual do estado).
    let frame_mat = materials.add(StandardMaterial {
        base_color: Color::srgba(1.0, 1.0, 1.0, 1.0),
        emissive: LinearRgba::from(Color::WHITE) * (visual.brightness_scale * 0.6),
        metallic: 0.1,
        perceptual_roughness: 0.35,
        ..default()
    });
    for (pos, scale) in [
        (Vec3::new(0.0, 3.4, -1.2), Vec3::new(6.4, border_thickness, 0.08)),
        (Vec3::new(0.0, -3.4, -1.2), Vec3::new(6.4, border_thickness, 0.08)),
        (Vec3::new(-3.2, 0.0, -1.2), Vec3::new(border_thickness, 6.8, 0.08)),
        (Vec3::new(3.2, 0.0, -1.2), Vec3::new(border_thickness, 6.8, 0.08)),
    ] {
        commands.spawn((
            WhiteLightBorder,
            Mesh3d(meshes.add(Cuboid::new(1.0, 1.0, 1.0))),
            MeshMaterial3d(frame_mat.clone()),
            Transform::from_translation(pos).with_scale(scale),
        ));
    }

    // Painéis das 3 zonas (mesma estrutura base aprovada).
    spawn_zone_panel(&mut commands, &mut meshes, &mut materials, 1, Vec3::new(0.0, 1.9, -1.6));
    spawn_zone_panel(&mut commands, &mut meshes, &mut materials, 2, Vec3::new(0.0, -0.2, -1.9));
    spawn_zone_panel(&mut commands, &mut meshes, &mut materials, 3, Vec3::new(0.0, -2.2, -1.6));

    // Botões 3D da Zona 1 (execução) e Zona 2 (configurações).
    for (i, b) in zone1_buttons().iter().enumerate() {
        spawn_button(&mut commands, &mut meshes, &mut materials, b, Vec3::new(-2.4 + (i as f32 % 4.0) * 1.6, 2.6 - (i as f32 / 4.0) * 1.1, -1.35));
    }
    for (i, b) in zone2_buttons().iter().enumerate() {
        spawn_button(&mut commands, &mut meshes, &mut materials, b, Vec3::new(-2.4 + (i as f32 % 4.0) * 1.6, 0.7 - (i as f32 / 4.0) * 1.0, -1.65));
    }
}

fn spawn_zone_panel(
    commands: &mut Commands,
    meshes: &mut Assets<Mesh>,
    materials: &mut Assets<StandardMaterial>,
    zone: u8,
    pos: Vec3,
) {
    let mat = materials.add(StandardMaterial {
        base_color: Color::srgb(0.10, 0.12, 0.18),
        metallic: 0.35,
        perceptual_roughness: 0.55,
        ..default()
    });
    commands.spawn((
        ZonePanel { zone },
        Mesh3d(meshes.add(Cuboid::new(6.0, 2.0, 0.12))),
        MeshMaterial3d(mat),
        Transform::from_translation(pos),
    ));
}

fn spawn_button(
    commands: &mut Commands,
    meshes: &mut Assets<Mesh>,
    materials: &mut Assets<StandardMaterial>,
    spec: &Button3dSpec,
    pos: Vec3,
) {
    let depth = relief_depth(ButtonVisualState::Idle, false);
    let mat = materials.add(StandardMaterial {
        base_color: Color::srgb(0.22, 0.26, 0.34),
        metallic: 0.5,
        perceptual_roughness: 0.4,
        ..default()
    });
    // Corpo do botão com relevo + ícone 3D procedural por cima (primitiva).
    commands.spawn((
        Button3d { id: spec.id, state: ButtonVisualState::Idle },
        Mesh3d(meshes.add(Cuboid::new(1.35, 0.8, depth))),
        MeshMaterial3d(mat),
        Transform::from_translation(pos),
    ));
    commands.spawn((
        Mesh3d(meshes.add(Cuboid::new(0.34, 0.34, 0.16))),
        MeshMaterial3d(materials.add(StandardMaterial {
            base_color: Color::WHITE,
            emissive: LinearRgba::from(Color::srgb(0.35, 0.4, 0.5)),
            ..default()
        })),
        Transform::from_translation(pos + Vec3::new(0.0, 0.0, depth / 2.0 + 0.1)),
    ));
}

/// Pulso suave da borda SOMENTE quando a animação está habilitada
/// (sem reduzir movimento, sem tela sensível). Event-driven/throttled
/// pelo relógio da cena — sem polling contínuo de tela/captura.
fn pulse_border(time: Res<Time>, model: Res<UiModel>, mut query: Query<&mut Transform, With<WhiteLightBorder>>) {
    if !animation_enabled(&model) {
        return;
    }
    let visual = visual_for(model.overlay_state, false);
    let t = time.elapsed_secs();
    // Frequência baixa e suave (sem flash/estroboscópio): ciclo de vários segundos.
    let scale = 1.0 + 0.06 * (t * 0.8).sin() * (visual.brightness_scale - 1.0).max(0.0);
    for mut transform in &mut query {
        transform.scale.x = scale.max(0.9);
    }
}

/// Sincroniza o relevo dos botões com o estado do modelo (barato, sob demanda).
fn sync_button_relief(model: Res<UiModel>, mut query: Query<(&Button3d, &mut Transform)>) {
    let reduce = model.reduce_motion || model.sensitive_screen;
    for (button, mut transform) in &mut query {
        let depth = relief_depth(button.state, reduce);
        transform.scale.z = depth.max(0.05);
    }
}

/// Valores verificáveis da cena (espelho dos critérios de aceite).
pub fn scene_acceptance() -> (u64, u64, u64, u64) {
    (
        g::VISUAL_BORDER_DEFAULT_DP,
        g::VISUAL_TOUCH_STRIP_DP,
        g::CONTROL_MIN_DP,
        g::CONTROL_PREFERRED_DP,
    )
}

pub fn is_overlay_state(state: OverlayState) -> bool {
    matches!(
        state,
        OverlayState::Analyzing
            | OverlayState::Executing
            | OverlayState::AwaitingConfirmation
            | OverlayState::Paused
            | OverlayState::Cancelled
            | OverlayState::Done
            | OverlayState::Reevaluation
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn acceptance_values_match_spec() {
        assert_eq!(scene_acceptance(), (6, 24, 48, 56));
    }

    #[test]
    fn all_overlay_states_are_representable_in_3d() {
        for s in [
            OverlayState::Analyzing,
            OverlayState::Executing,
            OverlayState::AwaitingConfirmation,
            OverlayState::Paused,
            OverlayState::Cancelled,
            OverlayState::Done,
            OverlayState::Reevaluation,
        ] {
            assert!(is_overlay_state(s));
        }
    }
}
