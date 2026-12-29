//! Provedores somente com API key (provedores do Jarvis + customizado HTTPS).
//! Sem IA local/GGUF. Chaves apenas por variável de ambiente/cofre externo,
//! mascaradas e rotacionáveis — nunca embutidas em código, config ou logs,
//! nunca reutilizar chaves encontradas em APKs (tratar como expostas).
//! Endpoint customizado: só HTTPS, anti-SSRF, sem credenciais na URL,
//! sem chave em query string, com aviso de processamento pelo provedor.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ProviderKind {
    OpenRouter,
    DeepSeek,
    Groq,
    SambaNova,
    Novita,
    NvidiaNim,
    Together,
    CustomHttps,
}

impl ProviderKind {
    pub fn label(&self) -> &'static str {
        match self {
            ProviderKind::OpenRouter => "OpenRouter",
            ProviderKind::DeepSeek => "DeepSeek",
            ProviderKind::Groq => "Groq",
            ProviderKind::SambaNova => "SambaNova",
            ProviderKind::Novita => "Novita",
            ProviderKind::NvidiaNim => "NVIDIA NIM",
            ProviderKind::Together => "Together",
            ProviderKind::CustomHttps => "Personalizado (HTTPS)",
        }
    }
    pub fn default_base_url(&self) -> Option<&'static str> {
        match self {
            ProviderKind::OpenRouter => Some("https://openrouter.ai/api/v1"),
            ProviderKind::DeepSeek => Some("https://api.deepseek.com"),
            ProviderKind::Groq => Some("https://api.groq.com/openai/v1"),
            ProviderKind::SambaNova => Some("https://api.sambanova.ai/v1"),
            ProviderKind::Novita => Some("https://api.novita.ai/openai/v1"),
            ProviderKind::NvidiaNim => Some("https://integrate.api.nvidia.com/v1"),
            ProviderKind::Together => Some("https://api.together.xyz/v1"),
            ProviderKind::CustomHttps => None,
        }
    }
    /// Variável de ambiente de onde a chave é lida (nunca embutida).
    pub fn api_key_env_var(&self) -> &'static str {
        match self {
            ProviderKind::OpenRouter => "OPENROUTER_API_KEY",
            ProviderKind::DeepSeek => "DEEPSEEK_API_KEY",
            ProviderKind::Groq => "GROQ_API_KEY",
            ProviderKind::SambaNova => "SAMBANOVA_API_KEY",
            ProviderKind::Novita => "NOVITA_API_KEY",
            ProviderKind::NvidiaNim => "NVIDIA_API_KEY",
            ProviderKind::Together => "TOGETHER_API_KEY",
            ProviderKind::CustomHttps => "CUSTOM_PROVIDER_API_KEY",
        }
    }
    pub fn requires_api_key(&self) -> bool {
        true
    }
}

pub const LOCAL_MODEL_ENABLED: bool = false;
pub const GGUF_ENABLED: bool = false;
pub const LOCAL_INFERENCE: &str = "removed";

/// Mascara segredo para exibição/logs: nunca mostrar a chave inteira.
pub fn mask_secret(secret: &str) -> String {
    if secret.len() <= 4 {
        "••••".to_string()
    } else {
        format!("••••{}", &secret[secret.len() - 4..])
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum EndpointError {
    NotHttps,
    ContainsCredentials,
    PrivateOrMetadataHost,
    KeyInQueryString,
}

fn is_private_or_metadata_host(host: &str) -> bool {
    let h = host.to_ascii_lowercase();
    h == "localhost"
        || h.ends_with(".local")
        || h.starts_with("127.")
        || h.starts_with("10.")
        || h.starts_with("192.168.")
        || h.starts_with("169.254.")
        || h == "metadata.google.internal"
        || (h.starts_with("172.") && h.split('.').nth(1).map(|s| s.parse::<u32>().unwrap_or(0)).map(|n| (16..=31).contains(&n)).unwrap_or(false))
}

/// Validação do endpoint customizado (anti-SSRF). Retorna a URL normalizada.
pub fn validate_custom_endpoint(url: &str) -> Result<String, EndpointError> {
    let trimmed = url.trim();
    if trimmed.contains('?') {
        // Chave em query string é proibida; query em geral não é aceita aqui.
        return Err(EndpointError::KeyInQueryString);
    }
    let rest = trimmed.strip_prefix("https://").ok_or(EndpointError::NotHttps)?;
    if rest.contains('@') {
        return Err(EndpointError::ContainsCredentials);
    }
    let host = rest.split('/').next().unwrap_or("");
    let host_only = host.split(':').next().unwrap_or(host);
    if host_only.is_empty() || is_private_or_metadata_host(host_only) {
        return Err(EndpointError::PrivateOrMetadataHost);
    }
    Ok(trimmed.to_string())
}

/// Aviso prévio obrigatório: prompts podem ser processados pelo provedor.
pub const PROVIDER_PROCESSING_NOTICE: &str =
    "Os prompts enviados podem ser processados e registrados pelo provedor conforme a política dele. Não envie senhas, chaves ou dados sensíveis.";

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn no_local_model_or_gguf_and_every_provider_needs_key() {
        assert!(!LOCAL_MODEL_ENABLED);
        assert!(!GGUF_ENABLED);
        assert_eq!(LOCAL_INFERENCE, "removed");
        for kind in [
            ProviderKind::OpenRouter, ProviderKind::DeepSeek, ProviderKind::Groq,
            ProviderKind::SambaNova, ProviderKind::Novita, ProviderKind::NvidiaNim,
            ProviderKind::Together, ProviderKind::CustomHttps,
        ] {
            assert!(kind.requires_api_key());
            assert!(!kind.api_key_env_var().is_empty());
        }
    }

    #[test]
    fn secrets_are_masked_never_shown_in_full() {
        assert_eq!(mask_secret("sk-exemplo-1234"), "••••1234");
        assert_eq!(mask_secret("abc"), "••••");
    }

    #[test]
    fn custom_endpoint_https_only_and_anti_ssrf() {
        assert!(validate_custom_endpoint("https://api.example.com/v1").is_ok());
        assert_eq!(validate_custom_endpoint("http://api.example.com/v1"), Err(EndpointError::NotHttps));
        assert_eq!(validate_custom_endpoint("https://user:pass@api.example.com/v1"), Err(EndpointError::ContainsCredentials));
        assert_eq!(validate_custom_endpoint("https://127.0.0.1/v1"), Err(EndpointError::PrivateOrMetadataHost));
        assert_eq!(validate_custom_endpoint("https://169.254.169.254/latest"), Err(EndpointError::PrivateOrMetadataHost));
        assert_eq!(validate_custom_endpoint("https://api.example.com/v1?key=abc"), Err(EndpointError::KeyInQueryString));
    }
}
