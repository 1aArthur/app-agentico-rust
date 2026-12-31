package br.com.cue.agentico.core

/**
 * Ferramentas tipadas por ID estável, mapeadas para APIs/Intents documentadas.
 * Shell livre, composição (`&&`, `;`, pipes), root e adb oculto são proibidos.
 */
enum class TestedState(val labelPt: String) {
    TESTED("Testada"),
    UNTESTED("Não testada"),
    UNKNOWN("Desconhecida"),
}

data class TypedTool(
    val id: String,
    val androidMapping: String,
    val idempotent: Boolean,
    val reversible: Boolean,
    val tested: TestedState,
) {
    fun mayRetryAfterVerification(): Boolean = idempotent && tested == TestedState.TESTED
    fun mayUndo(): Boolean = reversible && tested == TestedState.TESTED
}

object ToolCatalog {
    const val NO_SHELL_NO_ROOT_NO_HIDDEN_ADB: Boolean = true
    const val WORKING_DIRECTORY_IS_NOT_ANDROID_SANDBOX: Boolean = true

    val ANDROID_DOES_NOT_EXPOSE: List<String> = listOf(
        "Alternar rádios do sistema (Wi-Fi/dados/Bluetooth)",
        "Limpar dados de outro app",
        "Forçar parada de outro app",
        "Ler logs ou dados internos de outros apps",
        "Alterar configurações protegidas do sistema",
    )

    fun catalog(): List<TypedTool> = listOf(
        TypedTool("open_app", "Intent.ACTION_MAIN + LAUNCHER pelo pacote (API documentada)", true, true, TestedState.UNTESTED),
        TypedTool("open_screen_by_documented_intent", "Intent documentada da tela oficial (ex.: ACTION_SETTINGS)", true, true, TestedState.UNTESTED),
        TypedTool("query_readonly_state_public_api", "APIs públicas somente leitura (bateria, rede, armazenamento, versão)", true, true, TestedState.UNTESTED),
        TypedTool("tap_element", "AccessibilityService.performAction(ACTION_CLICK) no elemento alvo", false, false, TestedState.UNKNOWN),
        TypedTool("type_text", "AccessibilityService.setText somente em campo não sensível", false, false, TestedState.UNKNOWN),
        TypedTool("scroll", "AccessibilityService.performAction(ACTION_SCROLL_*) limitado ao viewport", false, true, TestedState.UNTESTED),
        TypedTool("wait", "Espera condicionada a evento/predicado com timeout+watchdog", true, true, TestedState.UNTESTED),
        TypedTool("read_screen_or_state", "AccessibilityService.getRootInActiveWindow (ação explícita por sessão)", true, true, TestedState.UNTESTED),
        TypedTool("overlay_controls", "WindowManager.addView (TYPE_APPLICATION_OVERLAY) só-indicador", true, true, TestedState.UNTESTED),
        TypedTool("run_command", "NUNCA shell livre: apenas mapeamentos tipados acima", false, false, TestedState.UNKNOWN),
        TypedTool("workflow_checkpoint", "Orquestração local com checkpoints e reversão explícita", true, true, TestedState.UNTESTED),
        TypedTool("web_playwright_bridge", "Bridge HTTPS externa autorizada para suítes Playwright (E2E/QA)", true, true, TestedState.UNTESTED),
        TypedTool("static_code_review", "Análise estática e arquitetura assistida sem execução de binários", true, true, TestedState.UNTESTED),
        TypedTool("osint_public_lookup", "Consulta somente leitura em fontes abertas públicas (DNS/CT/NVD)", true, true, TestedState.UNTESTED),
        TypedTool("log_triage_readonly", "Correlação defensiva de logs fornecidos manualmente pelo usuário", true, true, TestedState.UNTESTED),
        TypedTool("sbom_manifest_audit", "Auditoria declarativa de manifestos, permissões e dependências (SBOM)", true, true, TestedState.UNTESTED),
        TypedTool("analyze_image_multimodal", "Android Photo Picker (PickVisualMedia) + payload HTTPS image_url para provedor com visão", true, true, TestedState.UNTESTED),
        TypedTool("live_camera_frame_reader", "Camera2 API (Textura visível + intervalo explícito, encerrada em onPause)", true, true, TestedState.UNTESTED),
        TypedTool("media_projection_screen_reader", "MediaProjectionManager + VirtualDisplay + ImageReader (FGS com consentimento do sistema)", true, true, TestedState.UNTESTED),
    )

    fun find(id: String): TypedTool? = catalog().firstOrNull { it.id == id }

    fun isForbiddenToolId(id: String): Boolean {
        val lower = id.lowercase()
        return lower.contains("sh -c") ||
            lower.contains("bash -c") ||
            lower.contains("&&") ||
            lower.contains(';') ||
            lower.contains('|') ||
            lower.contains("$(") ||
            lower.contains('`') ||
            lower.startsWith("shell:") ||
            lower == "root" ||
            lower.contains("adb")
    }
}
