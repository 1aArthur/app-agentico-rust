package br.com.cue.agentico.system

import android.content.Context
import androidx.core.content.edit
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.BatchSize
import br.com.cue.agentico.core.GestureOption
import br.com.cue.agentico.core.ModelPrecisionConfig
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.SpecConstants
import br.com.cue.agentico.core.TimingMode

/**
 * Snapshot persistido das preferências locais do AnyClick Agent.
 * Nunca armazena API keys, senhas, tokens ou conteúdo sensível de conversa.
 */
data class PersistedPreferences(
    val reasoning: ReasoningLevel = ReasoningLevel.DEFAULT,
    val timing: TimingMode = TimingMode.MEDIUM,
    val approval: ApprovalLevel = ApprovalLevel.DEFAULT,
    val batchSize: BatchSize = BatchSize.DEFAULT,
    val gesture: GestureOption = GestureOption.DEFAULT,
    val reduceMotion: Boolean = false,
    val operationalTokenLimit: Long? = SpecConstants.TOKEN_BUDGET_DEFAULT,
    val provider: ProviderKind = ProviderKind.OPEN_ROUTER,
    val modelId: String = "openai/gpt-4o-mini",
    val customEndpoint: String = "",
    val borderWidthDp: Int = SpecConstants.VISUAL_BORDER_DEFAULT_DP,
    val opacity: Float = 0.94f,
    val scale: Float = 1.0f,
    val ttsVolume: Float = 0.9f,
    val ttsLanguageTag: String = "pt-BR",
    val disabledSkillIds: Set<String> = emptySet(),
    val precisionConfig: ModelPrecisionConfig = ModelPrecisionConfig(),
)

/**
 * Repositório local de preferências com persistência real entre sessões
 * (excluído de cloud backup via `data_extraction_rules.xml`).
 */
class PreferencesRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PersistedPreferences {
        val reasoning = runCatching {
            ReasoningLevel.valueOf(prefs.getString(KEY_REASONING, ReasoningLevel.DEFAULT.name).orEmpty())
        }.getOrDefault(ReasoningLevel.DEFAULT)

        val timing = runCatching {
            TimingMode.valueOf(prefs.getString(KEY_TIMING, TimingMode.MEDIUM.name).orEmpty())
        }.getOrDefault(TimingMode.MEDIUM)

        val approval = runCatching {
            ApprovalLevel.valueOf(prefs.getString(KEY_APPROVAL, ApprovalLevel.DEFAULT.name).orEmpty())
        }.getOrDefault(ApprovalLevel.DEFAULT)

        val batchRaw = prefs.getInt(KEY_BATCH, SpecConstants.BATCH_DEFAULT)
        val batchSize = when {
            batchRaw == BATCH_INFINITE_SENTINEL -> BatchSize.InfiniteLocalOnly
            batchRaw in SpecConstants.BATCH_OPTIONS -> BatchSize.Finite(batchRaw)
            else -> BatchSize.DEFAULT
        }

        val gesture = runCatching {
            GestureOption.valueOf(prefs.getString(KEY_GESTURE, GestureOption.DEFAULT.name).orEmpty())
        }.getOrDefault(GestureOption.DEFAULT)

        val provider = runCatching {
            ProviderKind.valueOf(prefs.getString(KEY_PROVIDER, ProviderKind.OPEN_ROUTER.name).orEmpty())
        }.getOrDefault(ProviderKind.OPEN_ROUTER)

        val limitRaw = prefs.getLong(KEY_TOKEN_LIMIT, SpecConstants.TOKEN_BUDGET_DEFAULT)
        val tokenLimit = if (limitRaw <= 0L) null else limitRaw

        val disabledSkills = prefs.getStringSet(KEY_DISABLED_SKILLS, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

        return PersistedPreferences(
            reasoning = reasoning,
            timing = timing,
            approval = approval,
            batchSize = batchSize,
            gesture = gesture,
            reduceMotion = prefs.getBoolean(KEY_REDUCE_MOTION, false),
            operationalTokenLimit = tokenLimit,
            provider = provider,
            modelId = prefs.getString(KEY_MODEL_ID, "openai/gpt-4o-mini").orEmpty().ifBlank { "openai/gpt-4o-mini" },
            customEndpoint = prefs.getString(KEY_CUSTOM_ENDPOINT, "").orEmpty(),
            borderWidthDp = prefs.getInt(KEY_BORDER_DP, SpecConstants.VISUAL_BORDER_DEFAULT_DP)
                .coerceIn(SpecConstants.VISUAL_BORDER_MIN_DP, SpecConstants.VISUAL_BORDER_MAX_DP),
            opacity = prefs.getFloat(KEY_OPACITY, 0.94f).coerceIn(0.45f, 1.0f),
            scale = prefs.getFloat(KEY_SCALE, 1.0f).coerceIn(0.8f, 1.35f),
            ttsVolume = prefs.getFloat(KEY_TTS_VOLUME, 0.9f).coerceIn(0f, 1f),
            ttsLanguageTag = prefs.getString(KEY_TTS_LANG, "pt-BR").orEmpty().ifBlank { "pt-BR" },
            disabledSkillIds = disabledSkills,
            precisionConfig = ModelPrecisionConfig(
                temperature = prefs.getFloat(KEY_PREC_TEMP, 0.2f),
                topP = prefs.getFloat(KEY_PREC_TOP_P, 0.90f),
                maxTokens = prefs.getInt(KEY_PREC_MAX_TOKENS, 2048),
                strictGrounding = prefs.getBoolean(KEY_PREC_GROUNDING, true),
                autoToolLoop = prefs.getBoolean(KEY_PREC_AUTO_TOOLS, true),
                maxToolHops = prefs.getInt(KEY_PREC_MAX_HOPS, 3),
            ).normalized(),
        )
    }

    fun save(snapshot: PersistedPreferences) {
        val batchInt = when (val b = snapshot.batchSize) {
            is BatchSize.Finite -> b.limit
            BatchSize.InfiniteLocalOnly -> BATCH_INFINITE_SENTINEL
        }
        prefs.edit {
            putString(KEY_REASONING, snapshot.reasoning.name)
            putString(KEY_TIMING, snapshot.timing.name)
            putString(KEY_APPROVAL, snapshot.approval.name)
            putInt(KEY_BATCH, batchInt)
            putString(KEY_GESTURE, snapshot.gesture.name)
            putBoolean(KEY_REDUCE_MOTION, snapshot.reduceMotion)
            putLong(KEY_TOKEN_LIMIT, snapshot.operationalTokenLimit ?: -1L)
            putString(KEY_PROVIDER, snapshot.provider.name)
            putString(KEY_MODEL_ID, snapshot.modelId)
            putString(KEY_CUSTOM_ENDPOINT, snapshot.customEndpoint)
            putInt(KEY_BORDER_DP, snapshot.borderWidthDp)
            putFloat(KEY_OPACITY, snapshot.opacity)
            putFloat(KEY_SCALE, snapshot.scale)
            putFloat(KEY_TTS_VOLUME, snapshot.ttsVolume)
            putString(KEY_TTS_LANG, snapshot.ttsLanguageTag)
            putStringSet(KEY_DISABLED_SKILLS, snapshot.disabledSkillIds)
            val safePrec = snapshot.precisionConfig.normalized()
            putFloat(KEY_PREC_TEMP, safePrec.temperature)
            putFloat(KEY_PREC_TOP_P, safePrec.topP)
            putInt(KEY_PREC_MAX_TOKENS, safePrec.maxTokens)
            putBoolean(KEY_PREC_GROUNDING, safePrec.strictGrounding)
            putBoolean(KEY_PREC_AUTO_TOOLS, safePrec.autoToolLoop)
            putInt(KEY_PREC_MAX_HOPS, safePrec.maxToolHops)
        }
    }

    companion object {
        private const val PREFS_NAME = "anyclick_preferences"
        private const val BATCH_INFINITE_SENTINEL = -1

        private const val KEY_REASONING = "reasoning"
        private const val KEY_TIMING = "timing"
        private const val KEY_APPROVAL = "approval"
        private const val KEY_BATCH = "batch"
        private const val KEY_GESTURE = "gesture"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_TOKEN_LIMIT = "token_limit"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_MODEL_ID = "model_id"
        private const val KEY_CUSTOM_ENDPOINT = "custom_endpoint"
        private const val KEY_BORDER_DP = "border_dp"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_SCALE = "scale"
        private const val KEY_TTS_VOLUME = "tts_volume"
        private const val KEY_TTS_LANG = "tts_lang"
        private const val KEY_DISABLED_SKILLS = "disabled_skills"
        private const val KEY_PREC_TEMP = "prec_temp"
        private const val KEY_PREC_TOP_P = "prec_top_p"
        private const val KEY_PREC_MAX_TOKENS = "prec_max_tokens"
        private const val KEY_PREC_GROUNDING = "prec_grounding"
        private const val KEY_PREC_AUTO_TOOLS = "prec_auto_tools"
        private const val KEY_PREC_MAX_HOPS = "prec_max_hops"
    }
}
