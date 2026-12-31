package br.com.cue.agentico.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URISyntaxException

/**
 * Provedores compatíveis com OpenAI somente com API key (sem IA local/GGUF).
 * Endpoint customizado: HTTPS + TLS estrito, porta 443, anti-SSRF cobrindo
 * IPv6 literal, 0.0.0.0, CGNAT, RFC1918, link-local, metadados e DNS privado.
 */
enum class ProviderKind(
    val label: String,
    val defaultBaseUrl: String?,
    val apiKeyEnvVar: String,
    val supportedReasoning: List<ReasoningLevel>,
) {
    OPEN_ROUTER(
        "OpenRouter",
        "https://openrouter.ai/api/v1",
        "OPENROUTER_API_KEY",
        listOf(ReasoningLevel.LOW, ReasoningLevel.MEDIUM, ReasoningLevel.HIGH, ReasoningLevel.MAX),
    ),
    DEEP_SEEK(
        "DeepSeek",
        "https://api.deepseek.com",
        "DEEPSEEK_API_KEY",
        listOf(ReasoningLevel.LOW, ReasoningLevel.MEDIUM, ReasoningLevel.HIGH),
    ),
    GROQ(
        "Groq",
        "https://api.groq.com/openai/v1",
        "GROQ_API_KEY",
        listOf(ReasoningLevel.LOW, ReasoningLevel.MEDIUM),
    ),
    SAMBA_NOVA(
        "SambaNova",
        "https://api.sambanova.ai/v1",
        "SAMBANOVA_API_KEY",
        emptyList(),
    ),
    NOVITA(
        "Novita",
        "https://api.novita.ai/openai/v1",
        "NOVITA_API_KEY",
        emptyList(),
    ),
    NVIDIA_NIM(
        "NVIDIA NIM",
        "https://integrate.api.nvidia.com/v1",
        "NVIDIA_API_KEY",
        listOf(ReasoningLevel.LOW, ReasoningLevel.MEDIUM, ReasoningLevel.HIGH),
    ),
    TOGETHER(
        "Together",
        "https://api.together.xyz/v1",
        "TOGETHER_API_KEY",
        emptyList(),
    ),
    CUSTOM_HTTPS(
        "Personalizado (HTTPS)",
        null,
        "CUSTOM_PROVIDER_API_KEY",
        emptyList(),
    );

    val requiresApiKey: Boolean get() = true
}

enum class EndpointError(val messagePt: String) {
    NOT_HTTPS("Apenas URLs HTTPS são permitidas"),
    CONTAINS_CREDENTIALS("Não inclua usuário ou senha na URL"),
    PRIVATE_OR_METADATA_HOST("Host local, privado, CGNAT, IPv6 literal ou metadados bloqueado"),
    INVALID_PORT("Apenas a porta padrão HTTPS (443) é permitida"),
    KEY_IN_QUERY_STRING("Parâmetros de query string não são permitidos"),
    MALFORMED_URL("URL inválida"),
    DNS_PRIVATE_TARGET("O domínio resolve para um endereço privado ou reservado"),
}

sealed class EndpointValidationResult {
    data class Valid(val url: String) : EndpointValidationResult()
    data class Invalid(val error: EndpointError) : EndpointValidationResult()
}

object ProviderPolicy {
    const val LOCAL_MODEL_ENABLED: Boolean = false
    const val GGUF_ENABLED: Boolean = false
    const val LOCAL_INFERENCE: String = "removed"

    const val PROVIDER_PROCESSING_NOTICE: String =
        "Os prompts enviados podem ser processados e registrados pelo provedor conforme a política dele. Não envie senhas, chaves ou dados sensíveis."

    private val BEARER_REGEX = Regex("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+")
    private val API_KEY_PARAM_REGEX = Regex("(?i)(api[_-]?key|token|password|senha)\\s*[=:]\\s*[^\\s&,;]+")
    private val SK_TOKEN_REGEX = Regex("\\bsk-[A-Za-z0-9_-]{4,}")

    fun maskSecret(secret: String): String =
        if (secret.length <= 4) "••••" else "••••${secret.takeLast(4)}"

    fun redactSecrets(input: String): String = input
        .replace(BEARER_REGEX, "Bearer [REDACTED]")
        .replace(API_KEY_PARAM_REGEX) { "${it.groupValues[1]}=[REDACTED]" }
        .replace(SK_TOKEN_REGEX, "sk-[REDACTED]")

    private fun isBlockedHostString(host: String): Boolean {
        val h = host.lowercase().trim()
        if (h.isEmpty()) return true
        // Bloqueia IPv6 literal e colchetes
        if (h.startsWith('[') || h.endsWith(']') || h.contains(':')) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h == "metadata.google.internal") {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return isBlockedIpv4Bytes(a, b)
        }
        return false
    }

    private fun isBlockedIpv4Bytes(a: Int, b: Int): Boolean =
        a == 0 || // 0.0.0.0/8
            a == 10 || // 10.0.0.0/8
            a == 127 || // 127.0.0.0/8
            (a == 100 && b in 64..127) || // CGNAT 100.64.0.0/10
            (a == 169 && b == 254) || // Link-local / metadata 169.254.0.0/16
            (a == 172 && b in 16..31) || // RFC1918 172.16.0.0/12
            (a == 192 && b == 168) || // RFC1918 192.168.0.0/16
            a >= 224 // Multicast / reservado

    fun isBlockedInetAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        return when (address) {
            is Inet4Address -> {
                val raw = address.address
                isBlockedIpv4Bytes(raw[0].toInt() and 0xFF, raw[1].toInt() and 0xFF)
            }
            is Inet6Address -> {
                val raw = address.address
                val first = raw[0].toInt() and 0xFF
                // Bloqueia fc00::/7 (ULA) e IPv4-mapped ::ffff:x.x.x.x apontando para privado
                if ((first and 0xFE) == 0xFC) return true
                val isV4Mapped = (0..9).all { raw[it].toInt() == 0 } &&
                    (raw[10].toInt() and 0xFF) == 0xFF &&
                    (raw[11].toInt() and 0xFF) == 0xFF
                if (isV4Mapped) {
                    return isBlockedIpv4Bytes(raw[12].toInt() and 0xFF, raw[13].toInt() and 0xFF)
                }
                false
            }
            else -> true
        }
    }

    fun validateCustomEndpoint(url: String): EndpointValidationResult {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
            return EndpointValidationResult.Invalid(EndpointError.MALFORMED_URL)
        }
        if (trimmed.contains('?') || trimmed.contains('#')) {
            return EndpointValidationResult.Invalid(EndpointError.KEY_IN_QUERY_STRING)
        }
        if (!trimmed.startsWith("https://")) {
            return EndpointValidationResult.Invalid(EndpointError.NOT_HTTPS)
        }
        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return EndpointValidationResult.Invalid(EndpointError.MALFORMED_URL)
        } catch (_: IllegalArgumentException) {
            return EndpointValidationResult.Invalid(EndpointError.MALFORMED_URL)
        }
        if (uri.scheme?.lowercase() != "https") {
            return EndpointValidationResult.Invalid(EndpointError.NOT_HTTPS)
        }
        if (!uri.userInfo.isNullOrEmpty() || trimmed.removePrefix("https://").substringBefore('/').contains('@')) {
            return EndpointValidationResult.Invalid(EndpointError.CONTAINS_CREDENTIALS)
        }
        if (uri.port != -1 && uri.port != 443) {
            return EndpointValidationResult.Invalid(EndpointError.INVALID_PORT)
        }
        val host = uri.host ?: return EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST)
        if (isBlockedHostString(host)) {
            return EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST)
        }
        return EndpointValidationResult.Valid(trimmed.trimEnd('/'))
    }

    /** Verifica resolução DNS real antes da conexão (deve ser chamado fora da main thread). */
    fun verifyDnsSafety(host: String): EndpointError? = try {
        val addresses = InetAddress.getAllByName(host)
        if (addresses.isEmpty() || addresses.any(::isBlockedInetAddress)) {
            EndpointError.DNS_PRIVATE_TARGET
        } else {
            null
        }
    } catch (_: Exception) {
        EndpointError.DNS_PRIVATE_TARGET
    }
}
