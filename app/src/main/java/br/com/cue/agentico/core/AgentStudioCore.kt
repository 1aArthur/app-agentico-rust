package br.com.cue.agentico.core

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Perfil real de precisão enviado ao provedor OpenAI-compatible (`/v1/chat/completions`).
 */
enum class PrecisionPreset(
    val labelPt: String,
    val descriptionPt: String,
    val temperature: Float,
    val topP: Float,
) {
    EXACT(
        labelPt = "Exato",
        descriptionPt = "Determinístico · código, OCR e cálculos",
        temperature = 0.0f,
        topP = 0.85f,
    ),
    PRECISE(
        labelPt = "Preciso",
        descriptionPt = "Alta fidelidade · recomendado para agentes",
        temperature = 0.2f,
        topP = 0.90f,
    ),
    BALANCED(
        labelPt = "Equilibrado",
        descriptionPt = "Bom balanceamento entre rigor e fluidez",
        temperature = 0.5f,
        topP = 0.95f,
    ),
    CREATIVE(
        labelPt = "Criativo",
        descriptionPt = "Ideação, textos e alternativas",
        temperature = 0.8f,
        topP = 1.0f,
    ),
}

data class ModelPrecisionConfig(
    val temperature: Float = 0.2f,
    val topP: Float = 0.90f,
    val maxTokens: Int = 2048,
    val strictGrounding: Boolean = true,
    val autoToolLoop: Boolean = true,
    val maxToolHops: Int = 3,
) {
    fun normalized(): ModelPrecisionConfig = copy(
        temperature = temperature.coerceIn(0f, 1.5f),
        topP = topP.coerceIn(0.1f, 1.0f),
        maxTokens = maxTokens.coerceIn(256, 8192),
        maxToolHops = maxToolHops.coerceIn(1, 5),
    )

    fun activePresetLabel(): String =
        PrecisionPreset.entries.firstOrNull {
            abs(it.temperature - temperature) < 0.03f && abs(it.topP - topP) < 0.03f
        }?.labelPt ?: "Personalizado"
}

enum class StudioEntryKind {
    COMMAND,
    RESULT,
    TOOL_CALL,
    ERROR,
    SYSTEM,
}

data class StudioConsoleEntry(
    val id: String,
    val kind: StudioEntryKind,
    val title: String,
    val body: String,
    val durationMs: Long? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class StudioFileItem(
    val name: String,
    val sizeBytes: Int,
    val lastModifiedMs: Long,
)

data class ParsedToolCall(
    val toolName: String,
    val argument: String,
    val rawLine: String,
)

data class StudioCommandResult(
    val ok: Boolean,
    val toolName: String,
    val output: String,
    val durationMs: Long,
)

/**
 * Política estrita de contenção para o workspace sandboxed do Mini Studio.
 * Nunca permite path traversal, shell livre ou arquivos executáveis.
 */
object StudioWorkspacePolicy {
    const val MAX_FILES = 24
    const val MAX_FILE_BYTES = 64 * 1024
    val ALLOWED_EXTENSIONS: Set<String> = setOf("txt", "md", "json", "csv", "log")
    private val SAFE_NAME_REGEX = Regex("^[A-Za-z0-9._-]{1,48}$")

    fun validateFileName(rawName: String): String? {
        val name = rawName.trim()
        if (name.isEmpty()) return "Informe um nome de arquivo."
        if (name.contains("..") || name.contains('/') || name.contains('\\') || name.contains('\u0000')) {
            return "Nome de arquivo inválido (caminho proibido)."
        }
        if (name.startsWith('.') || name.endsWith('.')) {
            return "Nome de arquivo inválido (não comece nem termine com ponto)."
        }
        if (!SAFE_NAME_REGEX.matches(name)) {
            return "Use apenas letras, números, ponto, traço ou sublinhado (máx. 48)."
        }
        val stem = name.substringBeforeLast('.', "")
        if (stem.isEmpty()) {
            return "Informe um nome antes da extensão."
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in ALLOWED_EXTENSIONS) {
            return "Extensão não permitida. Use: ${ALLOWED_EXTENSIONS.joinToString { ".$it" }}."
        }
        return null
    }
}

/**
 * Parser para chamadas `[FERRAMENTA]: comando | argumento` emitidas pelo modelo
 * e comandos digitados manualmente no terminal do Mini Studio.
 */
object StudioToolParser {
    private val TOOL_LINE_REGEX = Regex(
        """^\[?FERRAMENTA]?\s*:\s*([a-zA-Z0-9_-]+)(?:\s*\|\s*(.*))?$""",
        setOf(RegexOption.IGNORE_CASE),
    )

    fun extractFirstToolCall(rawModelText: String): ParsedToolCall? {
        var insideCodeFence = false
        rawModelText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                insideCodeFence = !insideCodeFence
                return@forEach
            }
            if (insideCodeFence) return@forEach
            val cleaned = trimmed
                .removePrefix("-")
                .removePrefix("*")
                .replace("**", "")
                .trim()
                .removeSurrounding("`")
                .trim()
            val match = TOOL_LINE_REGEX.matchEntire(cleaned) ?: return@forEach
            val name = match.groupValues[1].trim().lowercase()
            val arg = match.groupValues.getOrNull(2).orEmpty().trim()
            return ParsedToolCall(toolName = name, argument = arg, rawLine = cleaned)
        }
        return null
    }

    fun parseUserInput(rawInput: String): ParsedToolCall? {
        val trimmed = rawInput.trim().removePrefix("$").trim()
        if (trimmed.isEmpty()) return null
        val spaceIdx = trimmed.indexOfFirst { it.isWhitespace() }
        return if (spaceIdx < 0) {
            ParsedToolCall(toolName = trimmed.lowercase(), argument = "", rawLine = trimmed)
        } else {
            val name = trimmed.substring(0, spaceIdx).lowercase()
            val arg = trimmed.substring(spaceIdx + 1).trim()
            ParsedToolCall(toolName = name, argument = arg, rawLine = trimmed)
        }
    }
}

/**
 * Avaliador matemático seguro em Kotlin puro (recursive-descent, sem `eval`).
 * Suporta +, -, *, /, %, ^, parênteses, sqrt(), abs(), round(), min(a,b) / min(a;b), max(a,b) / max(a;b).
 */
object SafeMathEvaluator {
    fun evaluate(expression: String): Result<Double> = runCatching {
        val normalizedInput = normalizeExpression(expression)
        require(normalizedInput.isNotEmpty() && normalizedInput.length <= 160) {
            "Expressão vazia ou longa demais."
        }
        val parser = Parser(normalizedInput)
        val value = parser.parseExpression()
        parser.skipSpaces()
        require(parser.isAtEnd()) { "Token inesperado em '${normalizedInput.substring(parser.pos)}'." }
        require(value.isFinite()) { "Resultado inválido (infinito ou NaN)." }
        if (value == 0.0) 0.0 else value
    }

    private fun normalizeExpression(expression: String): String {
        val base = expression.trim()
            .replace('×', '*')
            .replace('÷', '/')
        if (base.isEmpty()) return base
        // Se usa ';' como separador de argumentos, todas as vírgulas são decimais (pt-BR).
        if (base.contains(';')) {
            return base.replace(',', '.')
        }
        // Sem ';', preserva vírgula dentro de min/max como separador de argumentos e converte
        // apenas vírgulas decimais fora dessas funções.
        val hasTwoArgFunc = base.contains("min(", ignoreCase = true) ||
            base.contains("max(", ignoreCase = true)
        return if (hasTwoArgFunc) base else base.replace(',', '.')
    }

    private class Parser(private val src: String) {
        var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        private fun eat(ch: Char): Boolean {
            skipSpaces()
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                left = when {
                    eat('+') -> left + parseTerm()
                    eat('-') -> left - parseTerm()
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                left = when {
                    eat('*') -> left * parsePower()
                    eat('/') -> {
                        val right = parsePower()
                        require(right != 0.0) { "Divisão por zero." }
                        left / right
                    }
                    eat('%') -> {
                        val right = parsePower()
                        require(right != 0.0) { "Módulo por zero." }
                        left % right
                    }
                    else -> return left
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double = when {
            eat('+') -> parseUnary()
            eat('-') -> -parseUnary()
            else -> parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (eat('(')) {
                val value = parseExpression()
                require(eat(')')) { "Parêntese ')' ausente." }
                return value
            }
            val start = pos
            val ch = peek() ?: error("Fim inesperado da expressão.")
            if (ch.isLetter()) {
                while (pos < src.length && src[pos].isLetter()) pos++
                val fn = src.substring(start, pos).lowercase()
                if (fn == "pi") return Math.PI
                if (fn == "e") return Math.E
                require(eat('(')) { "Função '$fn' exige parênteses." }
                val args = mutableListOf<Double>()
                args.add(parseExpression())
                while (eat(';') || eat(',')) {
                    args.add(parseExpression())
                }
                require(eat(')')) { "Parêntese ')' ausente em '$fn'." }
                return when (fn) {
                    "sqrt" -> {
                        require(args.size == 1 && args[0] >= 0.0) { "sqrt exige número >= 0." }
                        sqrt(args[0])
                    }
                    "abs" -> {
                        require(args.size == 1) { "abs exige 1 argumento." }
                        abs(args[0])
                    }
                    "round" -> {
                        require(args.size == 1) { "round exige 1 argumento." }
                        args[0].roundToLong().toDouble()
                    }
                    "min" -> {
                        require(args.size == 2) { "min exige 2 argumentos (use ',' ou ';')." }
                        minOf(args[0], args[1])
                    }
                    "max" -> {
                        require(args.size == 2) { "max exige 2 argumentos (use ',' ou ';')." }
                        maxOf(args[0], args[1])
                    }
                    else -> error("Função não suportada: $fn")
                }
            }
            if (ch.isDigit() || ch == '.') {
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos).toDoubleOrNull()
                    ?: error("Número inválido.")
            }
            error("Caractere inválido: '$ch'.")
        }
    }
}

/**
 * Instruções de precisão + manifesto enxuto do ambiente sandboxed enviadas ao modelo.
 */
object StudioSystemPromptBuilder {
    val AVAILABLE_COMMANDS_SUMMARY = listOf(
        "calc <expr>" to "Calculadora exata (+ - * / % ^ sqrt abs round min max)",
        "json_inspect <json>" to "Valida, formata e conta chaves/itens JSON",
        "text_stats <texto>" to "Conta linhas, palavras, caracteres e bytes",
        "regex_test <padrao>::<texto>" to "Testa regex com captura segura",
        "base64_enc <texto>" to "Codifica texto em Base64",
        "base64_dec <b64>" to "Decodifica Base64 para UTF-8",
        "hash_sha256 <texto>" to "Calcula digest SHA-256 real",
        "url_parse <url>" to "Analisa esquema, host, rota e chaves (mascara segredos)",
        "ws_ls" to "Lista arquivos do ambiente agent_workspace",
        "ws_write <arquivo>::<conteudo>" to "Salva nota/dados no sandbox (.txt/.md/.json/.csv/.log)",
        "ws_read <arquivo>" to "Lê arquivo do sandbox",
        "ws_delete <arquivo>" to "Remove arquivo do sandbox",
        "scratch_set <chave>::<valor>" to "Salva variável na memória de sessão",
        "scratch_get <chave>" to "Lê variável da memória de sessão",
        "scratch_list" to "Lista variáveis da memória de sessão",
        "diag_read" to "Lê diagnóstico seguro do Android",
        "ui_tree" to "Lê árvore de Acessibilidade segura atual",
        "screen_frame" to "Lê status do compartilhamento de tela",
        "time_now" to "Data/hora e fuso reais do dispositivo",
        "clear" to "Limpa o buffer do terminal",
        "help" to "Mostra todos os comandos do ambiente",
    )

    fun buildPrecisionSystemPrompt(
        enableToolLoop: Boolean,
        enableDeviceActions: Boolean = true,
    ): String = buildString {
        appendLine("Modo Alta Precisão ativo — AnyClick Agent.")
        appendLine("Regras obrigatórias de exatidão:")
        appendLine("- Responda sempre em português brasileiro (pt-BR), de forma verificável e objetiva.")
        appendLine("- Nunca chute números, hashes, JSON, horários, diagnósticos ou elementos de tela.")
        appendLine("- Diferencie claramente fatos verificados de suposições; se faltar informação, diga explicitamente.")
        if (enableToolLoop) {
            appendLine()
            appendLine("Você tem acesso a um ambiente sandboxed interno com ferramentas reais tipadas (sem shell OS livre).")
            appendLine("Quando precisar calcular, validar JSON/regex, gerar SHA-256, inspecionar URL, ler/salvar notas no workspace, ou ler diagnóstico/tela, responda APENAS com UMA linha:")
            appendLine("[FERRAMENTA]: nome | argumento")
            appendLine("Ferramentas disponíveis: calc, json_inspect, text_stats, regex_test (<padrao>::<texto>), base64_enc, base64_dec, hash_sha256, url_parse, ws_ls, ws_write (<arq>::<txt>), ws_read, ws_delete, scratch_set (<k>::<v>), scratch_get, scratch_list, diag_read, ui_tree, screen_frame, time_now.")
            appendLine("Após receber [RESULTADO_FERRAMENTA], entregue a resposta final clara e fundamentada.")
        }
        if (enableDeviceActions) {
            appendLine()
            appendLine("Quando o usuário pedir para EXECUTAR uma ação no celular (abrir Wi-Fi/Bluetooth/Configurações, voltar, ir para tela inicial, rolar, ou tocar em um botão visível na árvore de Acessibilidade), inclua UMA linha:")
            appendLine("[EXECUTAR]: TIPO | id=el_X | alvo=«Rótulo» | pkg=pacote.opcional | motivo=por quê | esperado=estado esperado | confianca=0.90")
            appendLine("Tipos permitidos: OPEN_WIFI_SETTINGS, OPEN_BLUETOOTH_SETTINGS, OPEN_SETTINGS, OPEN_APP, CLICK_ELEMENT, SCROLL_FORWARD, SCROLL_BACKWARD, NAVIGATE_BACK, OPEN_HOME, WAIT, DONE.")
            appendLine("Prefira SEMPRE id=el_X da lista de elementos quando disponível. Nunca proponha clique em senhas, códigos 2FA, cartões, PIX ou pagamentos.")
        }
    }.trim()
}
