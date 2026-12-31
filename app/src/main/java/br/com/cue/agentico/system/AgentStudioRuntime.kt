package br.com.cue.agentico.system

import android.content.Context
import android.util.Base64
import br.com.cue.agentico.AgentAccessibilityBridge
import br.com.cue.agentico.ScreenShareBridge
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.SafeMathEvaluator
import br.com.cue.agentico.core.StudioCommandResult
import br.com.cue.agentico.core.StudioFileItem
import br.com.cue.agentico.core.StudioSystemPromptBuilder
import br.com.cue.agentico.core.StudioWorkspacePolicy
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Ambiente de execução sandboxed interno do Mini Studio do AnyClick Agent.
 * - Zero shell OS, zero `Runtime.exec`, zero `ProcessBuilder`, zero código dinâmico.
 * - Workspace confinado em `filesDir/agent_workspace` com verificação de caminho canônico.
 */
class AgentStudioRuntime(private val context: Context) {
    private val workspaceLock = Any()
    private val workspaceDir: File by lazy {
        File(context.filesDir, WORKSPACE_FOLDER).apply { mkdirs() }
    }
    private val scratchpad = ConcurrentHashMap<String, String>()

    fun listWorkspaceFiles(): List<StudioFileItem> = synchronized(workspaceLock) {
        val dir = workspaceDir
        val files = dir.listFiles().orEmpty()
        files
            .filter { it.isFile && StudioWorkspacePolicy.validateFileName(it.name) == null }
            .sortedByDescending { it.lastModified() }
            .map {
                StudioFileItem(
                    name = it.name,
                    sizeBytes = it.length().toInt(),
                    lastModifiedMs = it.lastModified(),
                )
            }
    }

    fun listScratchpad(): Map<String, String> = scratchpad.toSortedMap()

    fun deleteWorkspaceFile(rawName: String): Result<String> = synchronized(workspaceLock) {
        runCatching {
            val file = resolveSafeFile(rawName)
            require(file.exists() && file.isFile) { "Arquivo '$rawName' não encontrado." }
            check(file.delete()) { "Falha ao remover '$rawName'." }
            "Removido: ${file.name}"
        }
    }

    fun readWorkspaceFile(rawName: String): Result<String> = synchronized(workspaceLock) {
        runCatching {
            val file = resolveSafeFile(rawName)
            require(file.exists() && file.isFile) { "Arquivo '$rawName' não encontrado." }
            file.readText(Charsets.UTF_8).take(StudioWorkspacePolicy.MAX_FILE_BYTES)
        }
    }

    fun writeWorkspaceFile(rawName: String, content: String): Result<String> = synchronized(workspaceLock) {
        runCatching {
            val file = resolveSafeFile(rawName)
            val existingCount = workspaceDir.listFiles().orEmpty()
                .count { it.isFile && StudioWorkspacePolicy.validateFileName(it.name) == null }
            if (!file.exists() && existingCount >= StudioWorkspacePolicy.MAX_FILES) {
                error("Limite de ${StudioWorkspacePolicy.MAX_FILES} arquivos no workspace atingido.")
            }
            val bytes = content.toByteArray(Charsets.UTF_8)
            require(bytes.size <= StudioWorkspacePolicy.MAX_FILE_BYTES) {
                "Conteúdo acima do limite seguro de ${StudioWorkspacePolicy.MAX_FILE_BYTES / 1024} KB."
            }
            file.writeBytes(bytes)
            "Salvo ${file.name} (${bytes.size} bytes)."
        }
    }

    fun execute(toolName: String, rawArg: String): StudioCommandResult {
        val start = System.currentTimeMillis()
        val cmd = toolName.trim().lowercase()
        val arg = rawArg.trim()
        val (ok, output) = try {
            when (cmd) {
                "help", "?" -> true to StudioSystemPromptBuilder.AVAILABLE_COMMANDS_SUMMARY
                    .joinToString("\n") { (c, d) -> "• $c — $d" }

                "calc" -> {
                    val res = SafeMathEvaluator.evaluate(arg)
                    res.fold(
                        onSuccess = { v ->
                            val formatted = if (v == v.toLong().toDouble() && kotlin.math.abs(v) < 1e15) {
                                v.toLong().toString()
                            } else {
                                String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
                            }
                            true to "$arg = $formatted"
                        },
                        onFailure = { false to (it.message ?: "Expressão inválida.") },
                    )
                }

                "json_inspect" -> inspectJson(arg)

                "text_stats" -> {
                    if (arg.isEmpty()) {
                        false to "Uso: text_stats <texto>"
                    } else {
                        val lines = arg.lines().size
                        val words = arg.split(Regex("\\s+")).count { it.isNotBlank() }
                        val bytes = arg.toByteArray(Charsets.UTF_8).size
                        true to "linhas=$lines | palavras=$words | caracteres=${arg.length} | bytes=$bytes"
                    }
                }

                "regex_test" -> runRegexTest(arg)

                "base64_enc" -> {
                    if (arg.isEmpty()) false to "Uso: base64_enc <texto>"
                    else true to Base64.encodeToString(arg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                }

                "base64_dec" -> runCatching {
                    require(arg.isNotBlank()) { "Uso: base64_dec <b64>" }
                    val compact = arg.filterNot { it.isWhitespace() }
                    val decoded = runCatching {
                        Base64.decode(compact, Base64.DEFAULT)
                    }.getOrElse {
                        Base64.decode(compact, Base64.URL_SAFE or Base64.NO_WRAP)
                    }
                    true to String(decoded, Charsets.UTF_8).take(4096)
                }.getOrElse { false to "Base64 inválido." }

                "hash_sha256" -> {
                    if (arg.isEmpty()) {
                        false to "Uso: hash_sha256 <texto>"
                    } else {
                        val md = MessageDigest.getInstance("SHA-256")
                        val digest = md.digest(arg.toByteArray(Charsets.UTF_8))
                        val hex = digest.joinToString("") { "%02x".format(it) }
                        true to hex
                    }
                }

                "url_parse" -> parseUrlSafe(arg)

                "ws_ls" -> {
                    val files = listWorkspaceFiles()
                    if (files.isEmpty()) {
                        true to "Workspace vazio (filesDir/agent_workspace)."
                    } else {
                        true to files.joinToString("\n") { "${it.name} (${it.sizeBytes} bytes)" }
                    }
                }

                "ws_write" -> {
                    val sep = arg.indexOf("::")
                    if (sep <= 0) {
                        false to "Uso: ws_write <arquivo.txt>::<conteudo>"
                    } else {
                        val name = arg.substring(0, sep).trim()
                        val body = arg.substring(sep + 2)
                        writeWorkspaceFile(name, body).fold(
                            onSuccess = { true to it },
                            onFailure = { false to (it.message ?: "Erro ao salvar.") },
                        )
                    }
                }

                "ws_read" -> readWorkspaceFile(arg).fold(
                    onSuccess = { true to it },
                    onFailure = { false to (it.message ?: "Erro ao ler.") },
                )

                "ws_delete" -> deleteWorkspaceFile(arg).fold(
                    onSuccess = { true to it },
                    onFailure = { false to (it.message ?: "Erro ao remover.") },
                )

                "scratch_set" -> {
                    val sep = arg.indexOf("::")
                    if (sep <= 0) {
                        false to "Uso: scratch_set <chave>::<valor>"
                    } else {
                        val key = arg.substring(0, sep).trim().take(32)
                        val value = arg.substring(sep + 2).trim().take(1024)
                        if (key.isEmpty()) {
                            false to "Chave vazia."
                        } else if (!scratchpad.containsKey(key) && scratchpad.size >= MAX_SCRATCH_KEYS) {
                            false to "Limite de $MAX_SCRATCH_KEYS variáveis na memória atingido."
                        } else {
                            scratchpad[key] = value
                            true to "Memória['$key'] = $value"
                        }
                    }
                }

                "scratch_get" -> {
                    val v = scratchpad[arg]
                    if (v != null) true to "$arg = $v" else false to "Chave '$arg' não encontrada."
                }

                "scratch_list" -> {
                    if (scratchpad.isEmpty()) true to "Memória de sessão vazia."
                    else true to scratchpad.entries.sortedBy { it.key }.joinToString("\n") { "${it.key} = ${it.value}" }
                }

                "diag_read" -> {
                    val d = SystemDiagnosticsReader.readSummary(context)
                    true to buildString {
                        appendLine("OS: ${d.osVersion}")
                        appendLine("App: ${d.appVersion}")
                        appendLine("Bateria: ${d.batteryStatus}")
                        appendLine("Rede: ${d.networkStatus}")
                        appendLine("Armazenamento: ${d.storageFreeBucket}")
                        appendLine("Permissões principais: ${d.grantedPermissionsCount}/2 (câmera opcional)")
                        append("Shizuku (opcional): ${ShizukuBridge.state.value.privilegeModeLabelPt}")
                    }
                }

                "ui_tree" -> {
                    val snap = AgentAccessibilityBridge.readGroundedSnapshot(allowWithoutSession = true)
                    if (snap == null) {
                        false to "Acessibilidade desconectada ou janela indisponível."
                    } else {
                        true to snap.toPromptBlock(maxItems = 24)
                    }
                }

                "screen_frame" -> {
                    val s = ScreenShareBridge.state.value
                    true to buildString {
                        appendLine("Ativo: ${if (s.active) "sim" else "não"}")
                        appendLine("Resolução: ${s.widthPx}x${s.heightPx} (${s.qualityPreset.labelPt})")
                        appendLine("Leituras: ${s.captureCount} | Puladas (iguais): ${s.skippedStaticCount}")
                        append("Última mudança: ${s.lastChangePercent?.let { "${it.roundToInt()}%" } ?: "n/d"}")
                    }
                }

                "time_now" -> {
                    val now = Date()
                    val br = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(now)
                    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(now)
                    true to "Local: $br (${TimeZone.getDefault().id})\nUTC: $iso"
                }

                else -> false to "Comando desconhecido: '$cmd'. Digite 'help' para ver as ferramentas seguras."
            }
        } catch (e: Exception) {
            false to ProviderPolicy.redactSecrets(e.message ?: "Erro interno ao executar '$cmd'.")
        }
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        return StudioCommandResult(
            ok = ok,
            toolName = cmd,
            output = ProviderPolicy.redactSecrets(output.take(4096)),
            durationMs = elapsed,
        )
    }

    private fun inspectJson(raw: String): Pair<Boolean, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false to "Uso: json_inspect <json>"
        return try {
            when {
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    val keys = obj.keys().asSequence().toList()
                    true to "Objeto JSON válido (${keys.size} chaves: ${keys.take(12).joinToString()})\n${obj.toString(2).take(1600)}"
                }
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    true to "Array JSON válido (${arr.length()} itens)\n${arr.toString(2).take(1600)}"
                }
                else -> false to "JSON deve começar com '{' ou '['."
            }
        } catch (e: Exception) {
            false to "JSON inválido: ${e.message}"
        }
    }

    private fun runRegexTest(arg: String): Pair<Boolean, String> {
        val sep = arg.indexOf("::")
        if (sep <= 0) return false to "Uso: regex_test <padrao>::<texto>"
        val pattern = arg.substring(0, sep).trim()
        val text = arg.substring(sep + 2).take(2048)
        if (pattern.length > 120) return false to "Padrão regex muito longo (máx. 120)."
        return runCatching {
            val regex = Regex(pattern)
            val matches = regex.findAll(text).take(20).map { it.value }.toList()
            if (matches.isEmpty()) {
                true to "Nenhuma correspondência encontrada."
            } else {
                true to "${matches.size} match(es): ${matches.joinToString(" | ")}"
            }
        }.getOrElse { false to "Regex inválida: ${it.message}" }
    }

    private fun parseUrlSafe(raw: String): Pair<Boolean, String> {
        if (raw.isBlank()) return false to "Uso: url_parse <https://...>"
        return runCatching {
            val uri = URI(raw.trim())
            val safeUserInfo = if (!uri.userInfo.isNullOrEmpty()) "[REDACTED]" else null
            val sensitiveKeys = setOf(
                "key", "token", "secret", "password", "passwd", "auth",
                "sig", "signature", "session", "bearer", "cookie", "credential", "jwt",
            )
            val safeQuery = uri.rawQuery?.let { q ->
                q.split('&').joinToString("&") { pair ->
                    val k = pair.substringBefore('=')
                    val low = k.lowercase()
                    if (sensitiveKeys.any { low.contains(it) }) {
                        "$k=[REDACTED]"
                    } else {
                        pair
                    }
                }
            } ?: "(nenhuma)"
            true to buildString {
                appendLine("Esquema: ${uri.scheme ?: "(n/d)"}")
                if (safeUserInfo != null) appendLine("Credenciais: $safeUserInfo")
                appendLine("Host: ${uri.host ?: "(n/d)"}")
                appendLine("Porta: ${if (uri.port >= 0) uri.port else "padrão"}")
                appendLine("Caminho: ${uri.path.orEmpty().ifEmpty { "/" }}")
                append("Query: $safeQuery")
            }
        }.getOrElse { false to "URL inválida: ${it.message}" }
    }

    private fun resolveSafeFile(rawName: String): File {
        val err = StudioWorkspacePolicy.validateFileName(rawName)
        require(err == null) { err ?: "Nome inválido." }
        val rootCanonical = workspaceDir.canonicalFile
        val candidate = File(rootCanonical, rawName.trim()).canonicalFile
        require(candidate.toPath().startsWith(rootCanonical.toPath())) {
            "Acesso fora do sandbox bloqueado."
        }
        return candidate
    }

    companion object {
        private const val WORKSPACE_FOLDER = "agent_workspace"
        private const val MAX_SCRATCH_KEYS = 32
    }
}
