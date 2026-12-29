//! Núcleo do app agêntico (spec aprovada em `/workspace/timing-profiles.json`).
//!
//! Fronteiras honestas deste crate:
//! - Sem segredos embutidos: chaves só por variável/cofre externo (ver `providers`).
//! - Sem IA local/GGUF: só provedores com API key.
//! - A camada Android real (overlay `SYSTEM_ALERT_WINDOW`, acessibilidade, intents)
//!   vive no shell Kotlin/JNI em `/android`; este núcleo é a lógica testável e pura.
//! - Nenhuma permissão é concedida por este código: ele apenas modela as regras.

pub mod approval;
pub mod batch;
pub mod diagnostics;
pub mod gesture;
pub mod overlay;
pub mod providers;
pub mod reasoning;
pub mod sensitive;
pub mod skills;
pub mod spec_generated;
pub mod timing;
pub mod tools;

pub use approval::{ApprovalLevel, ApprovalScope, Decision};
pub use batch::BatchSize;
pub use gesture::GestureOption;
pub use overlay::OverlayState;
pub use reasoning::ReasoningLevel;
pub use timing::TimingMode;
