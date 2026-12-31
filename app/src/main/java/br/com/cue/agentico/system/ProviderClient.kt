package br.com.cue.agentico.system

import br.com.cue.agentico.core.ChatMessage
import br.com.cue.agentico.core.EndpointValidationResult
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.ModelPrecisionConfig
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ProviderTelemetry
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import br.com.cue.agentico.core.VisionAttachmentPolicy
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
 * - Suporte multimodal a imagens (`image_url` data URLs) para provedores com visão.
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
        transientSystemPrompt: String? = null,
        precisionConfig: ModelPrecisionConfig = ModelPrecisionConfig(),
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

        val conversationMessages = messages.filterNot { it.isLocalNotice }
        val windowMessages = if (conversationMessages.size > 16) {
            conversationMessages.takeLast(16)
        } else {
            conversationMessages
        }
        val hasImagesToSend = windowMessages.withIndex().any { (idx, msg) ->
            msg.attachments.isNotEmpty() && VisionAttachmentPolicy.shouldIncludeImagesForIndex(idx, windowMessages.size)
        }
        if (hasImagesToSend && !provider.supportsVision) {
            return@withContext ProviderCallResult.Failure(
                "O provedor ${provider.label} não suporta leitura de imagens. Troque para OpenAI, Gemini API, OpenRouter ou outro provedor com Visão.",
            )
        }

        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val resolution = ReasoningPolicy.resolve(requestedReasoning, provider.supportedReasoning)
        val startedMs = System.currentTimeMillis()
        var conn: HttpsURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = if (hasImagesToSend) 60_000 else 45_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            activeConnection.set(conn)

            val payload = JSONObject().apply {
                put("model", modelId.ifBlank { provider.recommendedVisionModel ?: provider.defaultTextModel })
                val msgArray = JSONArray()
                transientSystemPrompt?.trim()?.takeIf { it.isNotEmpty() }?.let { sysPrompt ->
                    msgArray.put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", sysPrompt),
                    )
                }
                windowMessages.forEachIndexed { idx, m ->
                    val role = when (m.role) {
                        MessageRole.USER -> "user"
                        MessageRole.ASSISTANT -> "assistant"
                        MessageRole.SYSTEM -> "system"
                    }
                    val includeImages = m.role == MessageRole.USER &&
                        m.attachments.isNotEmpty() &&
                        VisionAttachmentPolicy.shouldIncludeImagesForIndex(idx, windowMessages.size)
                    val entry = JSONObject().put("role", role)
                    if (includeImages) {
                        val contentParts = JSONArray()
                        val textToSend = VisionAttachmentPolicy.effectivePromptText(m.text, m.attachments.size)
                        contentParts.put(
                            JSONObject()
                                .put("type", "text")
                                .put("text", textToSend),
                        )
                        m.attachments.forEach { attachment ->
                            contentParts.put(
                                JSONObject()
                                    .put("type", "image_url")
                                    .put(
                                        "image_url",
                                        JSONObject()
                                            .put("url", attachment.toDataUrl())
                                            .put("detail", attachment.imageDetail),
                                    ),
                            )
                        }
                        entry.put("content", contentParts)
                    } else {
                        entry.put("content", m.text)
                    }
                    msgArray.put(entry)
                }
                put("messages", msgArray)
                val safePrecision = precisionConfig.normalized()
                put("temperature", safePrecision.temperature.toDouble())
                put("top_p", safePrecision.topP.toDouble())
                put("max_tokens", safePrecision.maxTokens)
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
                val parsedError = runCatching {
                    val obj = JSONObject(body)
                    obj.optJSONObject("error")?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: obj.optString("message").takeIf { it.isNotBlank() }
                }.getOrNull()
                val safeMsg = ProviderPolicy.redactSecrets((parsedError ?: body).take(220))
                return@withContext ProviderCallResult.Failure("HTTP $code do provedor ${provider.label}: $safeMsg")
            }

            val json = JSONObject(body)
            val messageObj = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
            val content = extractMessageContent(messageObj)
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

    private fun extractMessageContent(messageObj: JSONObject?): String {
        if (messageObj == null) return ""
        val raw = messageObj.opt("content") ?: return ""
        return when (raw) {
            is String -> raw.trim()
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val item = raw.optJSONObject(i) ?: continue
                    val text = item.optString("text")
                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(text.trim())
                    }
                }
            }
            else -> raw.toString().trim()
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
