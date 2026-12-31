package br.com.cue.agentico.system

import br.com.cue.agentico.core.ChatMessage
import br.com.cue.agentico.core.EndpointValidationResult
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ProviderTelemetry
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

sealed class ProviderCallResult {
    data class Success(val text: String, val telemetry: ProviderTelemetry) : ProviderCallResult()
    data class Failure(val message: String) : ProviderCallResult()
}

/**
 * Cliente HTTPS compatível com OpenAI (`/v1/chat/completions`) endurecido:
 * - TLS estrito + validação anti-SSRF pré-conexão (incluindo DNS).
 * - Exclui avisos/erros locais (`isLocalNotice`) do payload enviado ao provedor.
 * - Limita leitura do corpo da resposta (512 KB) para evitar OOM.
 * - Bloqueio explícito de redirecionamentos 3xx (anti-SSRF).
 * - Cancelamento seguro sem spawn ilimitado de Threads.
 */
class OpenAiCompatibleClient {
    private val activeConnection = AtomicReference<HttpsURLConnection?>(null)
    private val cancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun cancelActive() {
        val conn = activeConnection.getAndSet(null) ?: return
        cancelScope.launch {
            runCatching { conn.disconnect() }
        }
    }

    suspend fun sendChatCompletion(
        provider: ProviderKind,
        customBaseUrl: String,
        apiKey: String,
        modelId: String,
        messages: List<ChatMessage>,
        requestedReasoning: ReasoningLevel,
    ): ProviderCallResult = withContext(Dispatchers.IO) {
        val rawBaseUrl = if (provider == ProviderKind.CUSTOM_HTTPS) {
            customBaseUrl
        } else {
            provider.defaultBaseUrl.orEmpty()
        }
        val baseUrl = when (val validation = ProviderPolicy.validateCustomEndpoint(rawBaseUrl)) {
            is EndpointValidationResult.Valid -> validation.url
            is EndpointValidationResult.Invalid -> {
                return@withContext ProviderCallResult.Failure(validation.error.messagePt)
            }
        }
        if (apiKey.isBlank()) {
            return@withContext ProviderCallResult.Failure("Configure uma API key válida para ${provider.label}.")
        }

        val host = runCatching { URI(baseUrl).host }.getOrNull()
            ?: return@withContext ProviderCallResult.Failure("Host HTTPS inválido.")
        val dnsError = ProviderPolicy.verifyDnsSafety(host)
        if (dnsError != null) {
            return@withContext ProviderCallResult.Failure(dnsError.messagePt)
        }

        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val resolution = ReasoningPolicy.resolve(requestedReasoning, provider.supportedReasoning)
        val startedMs = System.currentTimeMillis()
        var conn: HttpsURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            activeConnection.set(conn)

            val payload = JSONObject().apply {
                put("model", modelId.ifBlank { "openai/gpt-4o-mini" })
                val msgArray = JSONArray()
                // Filtra avisos/erros locais para nunca contaminar o contexto do provedor
                val conversationMessages = messages.filterNot { it.isLocalNotice }
                val windowMessages = if (conversationMessages.size > 16) {
                    conversationMessages.takeLast(16)
                } else {
                    conversationMessages
                }
                windowMessages.forEach { m ->
                    val role = when (m.role) {
                        MessageRole.USER -> "user"
                        MessageRole.ASSISTANT -> "assistant"
                        MessageRole.SYSTEM -> "system"
                    }
                    msgArray.put(JSONObject().put("role", role).put("content", m.text))
                }
                put("messages", msgArray)
                resolution.effortParamToSend?.let { effort ->
                    put("reasoning_effort", effort)
                }
            }

            conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
            if (code in 300..399) {
                return@withContext ProviderCallResult.Failure(
                    "Redirecionamento bloqueado por segurança anti-SSRF (HTTP $code).",
                )
            }

            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let(::readBoundedUtf8).orEmpty()

            if (code !in 200..299) {
                val safeMsg = ProviderPolicy.redactSecrets(body.take(220))
                return@withContext ProviderCallResult.Failure("HTTP $code do provedor ${provider.label}: $safeMsg")
            }

            val json = JSONObject(body)
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            val usage = json.optJSONObject("usage")
            val promptTokens = usage?.takeIf { it.has("prompt_tokens") }?.optInt("prompt_tokens")
            val completionTokens = usage?.takeIf { it.has("completion_tokens") }?.optInt("completion_tokens")

            if (content.isEmpty()) {
                return@withContext ProviderCallResult.Failure("Resposta vazia do provedor ${provider.label}.")
            }

            ProviderCallResult.Success(
                text = content,
                telemetry = ProviderTelemetry(
                    providerLabel = provider.label,
                    requestedReasoning = requestedReasoning,
                    effectiveReasoning = resolution.effective,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    durationMs = durationMs,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val safe = ProviderPolicy.redactSecrets(e.message ?: "Requisição cancelada ou falha de rede")
            ProviderCallResult.Failure(safe)
        } finally {
            activeConnection.compareAndSet(conn, null)
            runCatching { conn?.disconnect() }
        }
    }

    private fun readBoundedUtf8(stream: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        BufferedInputStream(stream).use { input ->
            while (total < MAX_RESPONSE_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES - total))
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 512 * 1024
    }
}
