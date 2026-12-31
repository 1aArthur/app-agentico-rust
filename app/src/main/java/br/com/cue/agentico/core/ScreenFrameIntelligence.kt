package br.com.cue.agentico.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Qualidade/nitidez de captura para o compartilhamento de tela.
 * Telas com texto pequeno, código ou formulários se beneficiam muito de 1280–1440px.
 */
enum class ScreenQualityPreset(
    val labelPt: String,
    val subtitlePt: String,
    val maxEdgePx: Int,
    val maxBytes: Int,
    val jpegQualities: IntArray,
    val imageDetail: String,
) {
    ECONOMY(
        labelPt = "960px Eco",
        subtitlePt = "Mais rápido · menor consumo de tokens",
        maxEdgePx = 960,
        maxBytes = 550 * 1024,
        jpegQualities = intArrayOf(78, 66, 54, 42),
        imageDetail = "auto",
    ),
    SHARP(
        labelPt = "1280px Nítido",
        subtitlePt = "Equilíbrio ideal para ler apps e botões",
        maxEdgePx = 1280,
        maxBytes = 750 * 1024,
        jpegQualities = intArrayOf(86, 76, 66, 54, 42),
        imageDetail = "high",
    ),
    ULTRA_OCR(
        labelPt = "1440px OCR",
        subtitlePt = "Texto miúdo, código, tabelas e logs",
        maxEdgePx = 1440,
        maxBytes = 950 * 1024,
        jpegQualities = intArrayOf(90, 82, 72, 62, 50),
        imageDetail = "high",
    ),
}

/**
 * Modos especializados de compreensão visual para telas compartilhadas.
 */
enum class ScreenAnalysisMode(
    val labelPt: String,
    val shortHintPt: String,
    val instructionPt: String,
) {
    COPILOT(
        labelPt = "Copiloto",
        shortHintPt = "Tela atual, mudança e próximo passo",
        instructionPt = "Identifique exatamente qual tela/app está visível, resuma o estado atual, destaque o que mudou em relação à leitura anterior e indique UMA próxima ação prática citando o rótulo exato do botão ou campo visível.",
    ),
    OCR_TEXT(
        labelPt = "Ler Texto",
        shortHintPt = "Extração fiel de textos e valores",
        instructionPt = "Transcreva fielmente todos os textos, títulos, mensagens de erro, números e rótulos legíveis na tela, organizados por seção (topo → meio → base). Não invente caracteres ilegíveis; marque como [ilegível].",
    ),
    UI_DEBUG(
        labelPt = "Erros & UI",
        shortHintPt = "Bugs visuais, alertas e correções",
        instructionPt = "Inspecione a tela como engenheiro Android/UX: liste erros, avisos, travamentos, cortes de texto, sobreposições, botões desabilitados ou fluxo confuso e sugira correções diretas e priorizadas.",
    ),
    EXPLAIN_SCREEN(
        labelPt = "Explicar",
        shortHintPt = "Explicação simples e clara",
        instructionPt = "Explique em português claro e direto o que esta tela mostra, para que servem as opções principais e se há alguma decisão importante antes de continuar.",
    ),
    SECURITY_CHECK(
        labelPt = "Segurança",
        shortHintPt = "Riscos, permissões e dados expostos",
        instructionPt = "Avalie riscos visíveis nesta tela: sinais de phishing, permissões sensíveis, cobranças, confirmações críticas ou possíveis segredos/tokens expostos. NUNCA repita valores de senhas, chaves ou dados pessoais no texto.",
    ),
}

/**
 * Assinatura luminosa ultraleve (16x16 = 256 amostras) usada para:
 * - Detectar telas em branco/pretas durante transições;
 * - Medir % real de mudança visual entre quadros sem enviar frames repetidos à IA.
 */
data class ScreenFrameSignature(
    val samples: IntArray,
    val meanLuminance: Float,
) {
    /**
     * Retorna se o quadro está praticamente inteiro preto/branco ou sem contraste visual.
     */
    fun isLikelyBlank(): Boolean {
        if (samples.isEmpty()) return true
        val min = samples.minOrNull() ?: 0
        val max = samples.maxOrNull() ?: 0
        val contrast = max - min
        return meanLuminance < 8f || contrast < 10
    }

    /**
     * Diferença percentual média (0f..100f) em relação a outra assinatura de mesmo tamanho.
     */
    fun differencePercent(other: ScreenFrameSignature?): Float {
        if (other == null || other.samples.size != samples.size || samples.isEmpty()) return 100f
        var diffSum = 0L
        var changedCells = 0
        for (i in samples.indices) {
            val d = abs(samples[i] - other.samples[i])
            diffSum += d
            // Mudança perceptível em célula 16x16 (evita ruído leve de compressão JPEG)
            if (d >= 12) changedCells++
        }
        val avgDeltaPct = (diffSum.toFloat() / (samples.size * 255f)) * 100f
        val spatialPct = (changedCells.toFloat() / samples.size.toFloat()) * 100f
        // Combina magnitude média com fração da área alterada para capturar pequenas popups/banners
        return (avgDeltaPct * 0.45f + spatialPct * 0.55f).coerceIn(0f, 100f)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScreenFrameSignature) return false
        return meanLuminance == other.meanLuminance && samples.contentEquals(other.samples)
    }

    override fun hashCode(): Int = 31 * samples.contentHashCode() + meanLuminance.hashCode()

    companion object {
        const val GRID_SIZE = 16
        const val AUTO_SKIP_CHANGE_THRESHOLD_PCT = 2.8f

        fun fromGrid(grid: IntArray): ScreenFrameSignature {
            val avg = if (grid.isEmpty()) 0f else grid.sum().toFloat() / grid.size.toFloat()
            return ScreenFrameSignature(samples = grid, meanLuminance = avg)
        }

        fun shouldSkipAutoAnalysis(
            skipUnchangedEnabled: Boolean,
            manualTrigger: Boolean,
            hasPreviousAnalyzedFrame: Boolean,
            changePercent: Float,
            thresholdPct: Float = AUTO_SKIP_CHANGE_THRESHOLD_PCT,
        ): Boolean {
            if (manualTrigger || !skipUnchangedEnabled || !hasPreviousAnalyzedFrame) return false
            return changePercent < thresholdPct
        }
    }
}

/**
 * Leitura estruturada da tela para alimentar os cards 3D do copiloto e o TTS limpo.
 */
data class ScreenReadingInsight(
    val screenLabel: String?,
    val changeSummary: String?,
    val nextAction: String?,
    val alertWarning: String?,
    val rawText: String,
    val changePercent: Float?,
    val timestampMs: Long,
) {
    val hasStructuredSections: Boolean
        get() = !screenLabel.isNullOrBlank() ||
            !changeSummary.isNullOrBlank() ||
            !nextAction.isNullOrBlank() ||
            !alertWarning.isNullOrBlank()

    fun compactSummaryForContinuity(maxChars: Int = 220): String {
        val parts = buildList {
            if (!screenLabel.isNullOrBlank()) add("Tela: $screenLabel")
            if (!nextAction.isNullOrBlank()) add("Ação sugerida: $nextAction")
            if (!alertWarning.isNullOrBlank()) add("Alerta: $alertWarning")
        }
        val base = if (parts.isNotEmpty()) parts.joinToString(" | ") else rawText.replace('\n', ' ')
        return base.trim().take(maxChars)
    }

    fun toSpeechText(): String {
        val spoken = if (hasStructuredSections) {
            buildList {
                screenLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                changeSummary?.takeIf { it.isNotBlank() }?.let { add(it) }
                alertWarning?.takeIf { it.isNotBlank() && !it.equals("nenhum", ignoreCase = true) }?.let {
                    add("Atenção: $it")
                }
                nextAction?.takeIf { it.isNotBlank() }?.let { add("Próximo passo: $it") }
            }.joinToString(". ")
        } else {
            rawText
        }
        return ScreenPromptBuilder.stripForSpeech(spoken)
    }
}

/**
 * Construtor de prompts de sistema e usuário otimizados para compreensão real de telas mobile.
 */
object ScreenPromptBuilder {
    private val TAG_SCREEN = Regex("""^\[?TELA]?\s*:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE))
    private val TAG_CHANGE = Regex("""^\[?MUDAN[ÇC]A]?\s*:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE))
    private val TAG_ACTION = Regex("""^\[?(?:A[ÇC][ÃA]O|PR[ÓO]XIMO PASSO)]?\s*:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE))
    private val TAG_ALERT = Regex("""^\[?ALERTA]?\s*:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE))

    fun buildSystemPrompt(
        mode: ScreenAnalysisMode,
        enableAgenticProposals: Boolean = false,
    ): String = buildString {
        appendLine("Você é o copiloto visual em tempo real do AnyClick Agent analisando uma captura de tela Android.")
        appendLine("Responda SEMPRE em português brasileiro (pt-BR), de forma objetiva, precisa e imediatamente útil.")
        appendLine("Regras de precisão e segurança:")
        appendLine("1. Baseie-se APENAS no que está realmente legível na imagem e na lista de elementos de Acessibilidade (se fornecida). Nunca invente botões, números ou estados ocultos.")
        appendLine("2. Cite rótulos exatos de botões, abas ou campos visíveis entre «aspas».")
        appendLine("3. Se notar senhas, códigos 2FA, chaves de API, dados bancários, CPF ou PIX, avise em ALERTA sem repetir os valores.")
        appendLine("4. Evite introduções genéricas (\"Nesta imagem vejo...\"). Vá direto ao ponto.")
        if (mode == ScreenAnalysisMode.COPILOT || mode == ScreenAnalysisMode.SECURITY_CHECK || enableAgenticProposals) {
            appendLine("5. Responda exatamente neste formato estruturado:")
            appendLine("[TELA]: nome/propósito da tela atual em 1 frase")
            appendLine("[MUDANÇA]: o que mudou desde a leitura anterior ou 'primeira leitura'")
            appendLine("[AÇÃO]: próximo passo único e objetivo citando o botão exato")
            appendLine("[ALERTA]: risco/erro visível ou 'nenhum'")
        } else {
            appendLine("5. Comece com [TELA]: nome/tipo da tela, seguido da análise solicitada em texto limpo e escaneável.")
        }
        if (enableAgenticProposals) {
            appendLine("6. Quando houver uma ação segura e clara para avançar na meta do usuário, inclua também UMA linha:")
            appendLine("[EXECUTAR]: TIPO | id=el_X | alvo=«Rótulo» | x=0.50 | y=0.80 | motivo=por quê | esperado=estado esperado | confianca=0.90")
            appendLine("Tipos permitidos: CLICK_ELEMENT, SCROLL_FORWARD, SCROLL_BACKWARD, NAVIGATE_BACK, OPEN_HOME, WAIT, DONE.")
            appendLine("Prefira SEMPRE o `id=el_X` da lista de Acessibilidade quando disponível. Nunca proponha clique em senha, PIX ou pagamento.")
        }
    }.trim()

    fun buildUserPrompt(
        mode: ScreenAnalysisMode,
        customQuestion: String,
        activeSkillTitle: String?,
        activeSkillTemplate: String?,
        frameChangePercent: Float?,
        previousReadings: List<String>,
        appContextBlock: String,
        goalText: String = "",
        groundedElementsBlock: String = "",
    ): String = buildString {
        val goal = goalText.trim()
        if (goal.isNotEmpty()) {
            appendLine("META AGÊNTICA DO USUÁRIO:")
            appendLine(goal)
            appendLine()
        }

        val question = customQuestion.trim()
        if (question.isNotEmpty()) {
            appendLine("Pergunta direta do usuário sobre a tela:")
            appendLine(question)
            appendLine()
            appendLine("Diretriz complementar (${mode.labelPt}): ${mode.instructionPt}")
        } else if (!activeSkillTemplate.isNullOrBlank()) {
            appendLine("[Skill ativa: ${activeSkillTitle ?: "Skill"} | Modo ${mode.labelPt}]")
            appendLine(activeSkillTemplate.trim())
            appendLine(mode.instructionPt)
        } else {
            appendLine("[Modo ${mode.labelPt}] ${mode.instructionPt}")
        }

        if (frameChangePercent != null) {
            appendLine()
            appendLine("Telemetria do quadro: mudança visual estimada de ${frameChangePercent.roundToInt()}% desde a última leitura enviada.")
        }

        if (groundedElementsBlock.isNotBlank()) {
            appendLine()
            appendLine(groundedElementsBlock.trim())
        }

        if (previousReadings.isNotEmpty()) {
            appendLine()
            appendLine("Contexto recente das leituras anteriores (continuidade):")
            previousReadings.takeLast(2).forEachIndexed { idx, summary ->
                appendLine("- Leitura -${previousReadings.takeLast(2).size - idx}: $summary")
            }
        }

        if (appContextBlock.isNotBlank()) {
            appendLine()
            append(appContextBlock.trim())
        }
    }.trim()

    fun parseReading(
        rawText: String,
        changePercent: Float?,
        timestampMs: Long,
    ): ScreenReadingInsight {
        var screenLabel: String? = null
        var changeSummary: String? = null
        var nextAction: String? = null
        var alertWarning: String? = null

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("-").removePrefix("*").trim()
            if (line.isEmpty()) return@forEach
            val clean = line.replace("**", "")
            when {
                screenLabel == null -> TAG_SCREEN.matchEntire(clean)?.let {
                    screenLabel = it.groupValues[1].trim().ifBlank { null }
                }
            }
            if (changeSummary == null) {
                TAG_CHANGE.matchEntire(clean)?.let {
                    changeSummary = it.groupValues[1].trim().ifBlank { null }
                }
            }
            if (nextAction == null) {
                TAG_ACTION.matchEntire(clean)?.let {
                    nextAction = it.groupValues[1].trim().ifBlank { null }
                }
            }
            if (alertWarning == null) {
                TAG_ALERT.matchEntire(clean)?.let {
                    val value = it.groupValues[1].trim()
                    alertWarning = value.takeUnless { v ->
                        v.isBlank() || v.equals("nenhum", ignoreCase = true) || v.equals("nenhuma", ignoreCase = true)
                    }
                }
            }
        }

        return ScreenReadingInsight(
            screenLabel = screenLabel,
            changeSummary = changeSummary,
            nextAction = nextAction,
            alertWarning = alertWarning,
            rawText = rawText.trim(),
            changePercent = changePercent,
            timestampMs = timestampMs,
        )
    }

    /**
     * Remove marcação Markdown, símbolos ruidosos e blocos de código antes do TTS falar.
     */
    fun stripForSpeech(text: String, maxChars: Int = 520): String =
        text
            .replace(Regex("```[\\s\\S]*?```"), " bloco de código omitido ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("https?://\\S+"), "link")
            .replace(Regex("[#*_~|]"), " ")
            .replace(Regex("[«»]"), "\"")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxChars)
}
