package br.com.cue.agentico.core

/**
 * Diagnóstico somente leitura processado localmente por padrão.
 * Stdout/stderr bruto nunca sai do dispositivo nem entra em logs.
 */
data class DiagnosticSummary(
    val batteryStatus: String,
    val networkStatus: String,
    val storageFreeBucket: String,
    val osVersion: String,
    val grantedPermissionsCount: Int,
    val appVersion: String,
)

data class ActionPreview(
    val effect: String,
    val destination: String,
    val dataCategories: List<String>,
    val sensitiveDataPresent: Boolean,
)

object DiagnosticsPolicy {
    const val RAW_OUTPUT_NEVER_SENT_OR_LOGGED: Boolean = true
    const val DIAGNOSTICS_LOCAL_ONLY_BY_DEFAULT: Boolean = true

    fun buildPreview(
        effect: String,
        destination: String,
        dataCategories: List<String>,
    ): ActionPreview {
        val redactedEffect = ProviderPolicy.redactSecrets(effect)
        val redactedDest = ProviderPolicy.redactSecrets(destination)
        val sensitive = dataCategories.any { c ->
            val l = c.lowercase()
            l.contains("senha") || l.contains("password") || l.contains("banc") ||
                l.contains("otp") || l.contains("2fa") || l.contains("api_key") ||
                l.contains("chave") || l.contains("bearer") || l.contains("cart") ||
                l.contains("cpf") || l.contains("document")
        }
        return ActionPreview(
            effect = redactedEffect,
            destination = redactedDest,
            dataCategories = dataCategories,
            sensitiveDataPresent = sensitive,
        )
    }

    fun previewIsSafeToShow(preview: ActionPreview): Boolean =
        preview.dataCategories.none {
            val l = it.lowercase()
            l.contains("sk-") || l.contains("password=") || l.contains("api_key=") || l.contains("bearer ")
        }
}
