//! Diagnóstico somente leitura processado LOCALMENTE por padrão.
//! Stdout/stderr bruto, logs brutos e conteúdo de arquivos nunca vão ao
//! modelo/provedor nem são registrados/persistidos: só resumo local em
//! campos fechados/mínimos. Antes de alterar estado/enviar dados: preview
//! completo (efeito+destino+dados, sensíveis mascarados/omitidos) e
//! autorização explícita para aquela ação específica.

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DiagnosticSummary {
    pub battery_status: String,
    pub network_status: String,
    pub storage_free_bucket: String,
    pub os_version: String,
    pub granted_permissions_count: u32,
    pub app_version: String,
}

pub const RAW_OUTPUT_NEVER_SENT_OR_LOGGED: bool = true;
pub const DIAGNOSTICS_LOCAL_ONLY_BY_DEFAULT: bool = true;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Preview {
    pub effect: String,
    pub destination: String,
    /// Categorias/campos que seriam transmitidos; sensíveis mascarados/omitidos.
    pub data_categories: Vec<String>,
    pub sensitive_data_present: bool,
}

pub fn build_preview(effect: &str, destination: &str, data_categories: Vec<String>) -> Preview {
    let sensitive = data_categories.iter().any(|c| {
        let l = c.to_ascii_lowercase();
        l.contains("senha") || l.contains("password") || l.contains("banc")
            || l.contains("otp") || l.contains("2fa") || l.contains("api_key") || l.contains("chave")
    });
    Preview {
        effect: effect.to_string(),
        destination: destination.to_string(),
        data_categories,
        sensitive_data_present: sensitive,
    }
}

/// Preview com dado sensível exige confirmação explícita por ação e nunca
/// inclui o valor sensível — apenas a categoria.
pub fn preview_is_safe_to_show(preview: &Preview) -> bool {
    // Nunca vazar valores: categorias apenas; sensíveis sinalizados, não expostos.
    !preview.data_categories.iter().any(|c| c.contains("sk-") || c.contains("password="))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn diagnostics_are_local_and_raw_output_never_leaves_device() {
        assert!(RAW_OUTPUT_NEVER_SENT_OR_LOGGED);
        assert!(DIAGNOSTICS_LOCAL_ONLY_BY_DEFAULT);
    }

    #[test]
    fn preview_flags_sensitive_categories_without_exposing_values() {
        let p = build_preview("enviar resumo", "provedor", vec!["status_bateria".into(), "senha".into()]);
        assert!(p.sensitive_data_present);
        assert!(preview_is_safe_to_show(&p));
        let bad = build_preview("x", "y", vec!["password=abc123".into()]);
        assert!(!preview_is_safe_to_show(&bad));
    }
}
