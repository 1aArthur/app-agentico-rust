//! Binário de validação desktop da cena 3D.
//! No Android real, a mesma cena roda dentro do shell Kotlin/JNI;
//! o overlay sobre outros apps é responsabilidade do shell (`/android`).

use agent_3d::scene::build_app;
use agent_3d::state::UiModel;

fn main() {
    let mut app = build_app(UiModel::default());
    app.run();
}
