package br.com.cue.agentico.core

/**
 * Detecção fail-closed de telas/campos sensíveis sem ler valores.
 * Dúvida ou sinal sensível suspende overlay e automação imediatamente.
 */
enum class SensitiveSignal(val labelPt: String) {
    LOGIN_SCREEN("Tela de login"),
    PAYMENT_CHECKOUT_SCREEN("Pagamento / checkout"),
    SYSTEM_PERMISSION_DIALOG("Diálogo de permissão do sistema"),
    PASSWORD_FIELD("Campo de senha"),
    BANKING_FINANCIAL_FIELD("Campo bancário / financeiro"),
    OTP_2FA_CODE_FIELD("Código OTP / 2FA"),
    API_KEY_FIELD("Chave de API"),
    DOCUMENT_FIELD("Documento pessoal"),
    UNCERTAIN("Sinal incerto (fail-closed)"),
}

data class SensitiveAssessment(
    val suspended: Boolean,
    val mayReadValues: Boolean,
)

object SensitivePolicy {
    val SENSITIVE_CATEGORIES_NEVER_READ: List<String> = listOf(
        "senha/password",
        "dados_bancarios_financeiros",
        "codigos_otp_2fa",
        "chaves_api_keys",
        "documentos",
    )

    val PROHIBITED: List<String> = listOf(
        "privileged_root_commands",
        "privilege_escalation",
        "hiding_activity_or_indicator",
        "continuous_background_capture",
    )

    fun assess(signals: List<SensitiveSignal>): SensitiveAssessment {
        val suspended = signals.isNotEmpty()
        return SensitiveAssessment(
            suspended = suspended,
            mayReadValues = !suspended,
        )
    }
}
