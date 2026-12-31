package br.com.cue.agentico.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.ModelPrecisionConfig
import br.com.cue.agentico.core.PrecisionPreset
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.StudioConsoleEntry
import br.com.cue.agentico.core.StudioEntryKind
import br.com.cue.agentico.core.StudioFileItem
import br.com.cue.agentico.core.StudioWorkspacePolicy
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.WarningAmber
import java.util.Locale

/**
 * Mini Studio do Agente (sob demanda — não polui as telas principais).
 * Reúne:
 * 1) Terminal sandboxed com ferramentas reais tipadas (sem shell OS livre);
 * 2) Controles reais de Precisão do modelo (`temperature`, `top_p`, `max_tokens`, grounding e auto-tools);
 * 3) Ambiente `agent_workspace` (arquivos locais seguros + memória de sessão).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MiniStudioSheet(
    precisionConfig: ModelPrecisionConfig,
    selectedReasoning: ReasoningLevel,
    consoleEntries: List<StudioConsoleEntry>,
    workspaceFiles: List<StudioFileItem>,
    scratchpad: Map<String, String>,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onApplyPreset: (PrecisionPreset) -> Unit,
    onSelectReasoning: (ReasoningLevel) -> Unit,
    onUpdatePrecision: ((ModelPrecisionConfig) -> ModelPrecisionConfig) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onClearConsole: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onReadFile: (String) -> Unit,
    onDeleteFile: (String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=Terminal, 1=Precisão, 2=Ambiente
    var cmdDraft by rememberSaveable { mutableStateOf("") }
    var fileNameDraft by rememberSaveable { mutableStateOf("notas.md") }
    var fileBodyDraft by rememberSaveable { mutableStateOf("") }
    var fileNameError by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF140307),
        contentColor = LuminousWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Cabeçalho do Mini Studio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Color(0xFF3E0A16),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.8f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Mini Studio do Agente",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LuminousWhite,
                        )
                        Text(
                            text = "${precisionConfig.activePresetLabel()} · temp ${String.format(Locale.US, "%.2f", precisionConfig.temperature)} · ${workspaceFiles.size} arq(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceSilver,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("studio_close_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar Studio", tint = IceSilver)
                }
            }

            // Seletor de 3 abas
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    Triple(0, "Terminal", Icons.Rounded.Terminal),
                    Triple(1, "Precisão", Icons.Rounded.Tune),
                    Triple(2, "Ambiente", Icons.Rounded.Folder),
                ).forEach { (idx, label, icon) ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        leadingIcon = {
                            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonPrimary.copy(alpha = 0.35f),
                            selectedLabelColor = LuminousWhite,
                        ),
                        modifier = Modifier.testTag("studio_tab_${label.lowercase()}"),
                    )
                }
            }

            when (selectedTab) {
                // === TAB 0: TERMINAL SANDBOXED ===
                0 -> {
                    val listState = rememberLazyListState()
                    LaunchedEffect(consoleEntries.size) {
                        if (consoleEntries.isNotEmpty()) {
                            listState.animateScrollToItem(consoleEntries.lastIndex)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Console seguro (${consoleEntries.size} entradas)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    val full = consoleEntries.joinToString("\n\n") {
                                        "${it.title}\n${it.body}".trim()
                                    }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Mini Studio Log", full))
                                    Toast.makeText(context, "Log copiado.", Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar log", tint = IceSilver, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onClearConsole, modifier = Modifier.testTag("studio_clear_button")) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpar console", tint = DestructiveEdge, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Surface(
                        color = Color(0xFF0A0104),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 190.dp, max = 280.dp),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(consoleEntries, key = { it.id }) { entry ->
                                val titleColor = when (entry.kind) {
                                    StudioEntryKind.COMMAND -> CrimsonBright
                                    StudioEntryKind.TOOL_CALL -> WarningAmber
                                    StudioEntryKind.ERROR -> DestructiveEdge
                                    StudioEntryKind.RESULT -> IceSilver
                                    StudioEntryKind.SYSTEM -> MutedSteel
                                }
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = titleColor,
                                        )
                                        entry.durationMs?.let { ms ->
                                            Text(
                                                text = "${ms}ms",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MutedSteel,
                                            )
                                        }
                                    }
                                    if (entry.body.isNotBlank()) {
                                        Text(
                                            text = entry.body,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (entry.kind == StudioEntryKind.ERROR) WarningAmber else LuminousWhite,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Chips rápidos de comandos reais
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("help", "diag_read", "ui_tree", "screen_frame", "ws_ls", "time_now", "calc (120*1.18)+45").forEach { quick ->
                            Surface(
                                color = Color(0xFF28070F),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        onExecuteCommand(quick)
                                    },
                            ) {
                                Text(
                                    text = quick,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = IceSilver,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = cmdDraft,
                            onValueChange = { cmdDraft = it },
                            placeholder = { Text("calc 2^8 | hash_sha256 oi | ws_ls") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_command_input"),
                        )
                        IconButton(
                            onClick = {
                                if (cmdDraft.isNotBlank()) {
                                    onExecuteCommand(cmdDraft)
                                    cmdDraft = ""
                                }
                            },
                            enabled = cmdDraft.isNotBlank(),
                            modifier = Modifier.testTag("studio_run_command_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Executar comando",
                                tint = if (cmdDraft.isNotBlank()) CrimsonBright else MutedSteel,
                            )
                        }
                    }
                }

                // === TAB 1: PRECISÃO DO MODELO ===
                1 -> {
                    Text(
                        text = "Pensamento / Raciocínio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ReasoningLevel.entries.forEach { level ->
                            FilterChip(
                                selected = selectedReasoning == level,
                                onClick = { onSelectReasoning(level) },
                                label = { Text(level.labelPt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonBright.copy(alpha = 0.28f),
                                    selectedLabelColor = LuminousWhite,
                                ),
                                modifier = Modifier.testTag("studio_reasoning_${level.effortParam}"),
                            )
                        }
                    }

                    Text(
                        text = "Perfis rápidos (enviados diretamente à API)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PrecisionPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = precisionConfig.activePresetLabel() == preset.labelPt,
                                onClick = { onApplyPreset(preset) },
                                label = { Text("${preset.labelPt} (${preset.temperature})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonBright.copy(alpha = 0.28f),
                                    selectedLabelColor = LuminousWhite,
                                ),
                                modifier = Modifier.testTag("precision_preset_${preset.name.lowercase()}"),
                            )
                        }
                    }

                    InsetWell3d(borderColor = CrimsonPrimary.copy(alpha = 0.45f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Temperature: ${String.format(Locale.US, "%.2f", precisionConfig.temperature)} (menor = mais exato)",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                            )
                            Slider(
                                value = precisionConfig.temperature,
                                onValueChange = { v -> onUpdatePrecision { it.copy(temperature = v) } },
                                valueRange = 0f..1.2f,
                            )
                            Text(
                                text = "Top-P: ${String.format(Locale.US, "%.2f", precisionConfig.topP)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                            )
                            Slider(
                                value = precisionConfig.topP,
                                onValueChange = { v -> onUpdatePrecision { it.copy(topP = v) } },
                                valueRange = 0.2f..1.0f,
                            )
                            Text(
                                text = "Máximo de tokens de saída: ${precisionConfig.maxTokens}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(512, 1024, 2048, 4096).forEach { tok ->
                                    FilterChip(
                                        selected = precisionConfig.maxTokens == tok,
                                        onClick = { onUpdatePrecision { it.copy(maxTokens = tok) } },
                                        label = { Text("$tok") },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ancoragem rigorosa (Anti-chute)", style = MaterialTheme.typography.labelMedium, color = LuminousWhite)
                            Text("Instrui o modelo a nunca inventar números ou botões", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                        }
                        Switch(
                            checked = precisionConfig.strictGrounding,
                            onCheckedChange = { checked -> onUpdatePrecision { it.copy(strictGrounding = checked) } },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-ferramentas (até ${precisionConfig.maxToolHops} passos)", style = MaterialTheme.typography.labelMedium, color = LuminousWhite)
                            Text("Permite ao modelo chamar calc, SHA-256, JSON, workspace e diagnóstico", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                        }
                        Switch(
                            checked = precisionConfig.autoToolLoop,
                            onCheckedChange = { checked -> onUpdatePrecision { it.copy(autoToolLoop = checked) } },
                        )
                    }
                }

                // === TAB 2: AMBIENTE / WORKSPACE ===
                2 -> {
                    Surface(
                        color = Color(0xFF28070F),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Sandbox: filesDir/agent_workspace · ${StudioWorkspacePolicy.ALLOWED_EXTENSIONS.joinToString { ".$it" }} · máx. ${StudioWorkspacePolicy.MAX_FILES} arq / 64 KB · sem shell OS.",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = fileNameDraft,
                            onValueChange = {
                                fileNameDraft = it
                                fileNameError = null
                            },
                            label = { Text("Arquivo") },
                            isError = fileNameError != null,
                            singleLine = true,
                            modifier = Modifier.weight(0.9f),
                        )
                        ReliefButton3d(
                            label = "Salvar",
                            icon = Icons.Rounded.Add,
                            kind = ButtonKind.CONFIRM,
                            onClick = {
                                val err = StudioWorkspacePolicy.validateFileName(fileNameDraft)
                                if (err != null) {
                                    fileNameError = err
                                } else {
                                    fileNameError = null
                                    onCreateFile(fileNameDraft.trim(), fileBodyDraft)
                                    fileBodyDraft = ""
                                }
                            },
                            enabled = fileNameDraft.isNotBlank(),
                            reduceMotion = reduceMotion,
                            modifier = Modifier.width(126.dp),
                            testTag = "studio_save_file_button",
                        )
                    }
                    fileNameError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmber,
                        )
                    }
                    OutlinedTextField(
                        value = fileBodyDraft,
                        onValueChange = { fileBodyDraft = it },
                        placeholder = { Text("Conteúdo do arquivo no sandbox...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (workspaceFiles.isEmpty()) {
                        InsetWell3d {
                            Text(
                                text = "Nenhum arquivo salvo ainda. Crie uma nota acima ou peça à IA para usar ws_write.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 190.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(workspaceFiles, key = { it.name }) { item ->
                                Surface(
                                    color = Color(0xFF23060D),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clickable {
                                                onReadFile(item.name)
                                                selectedTab = 0
                                            }
                                            .padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.labelMedium, color = LuminousWhite)
                                            Text("${item.sizeBytes} bytes · toque para abrir no terminal", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                                        }
                                        IconButton(onClick = { onDeleteFile(item.name) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir arquivo", tint = DestructiveEdge, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (scratchpad.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(16.dp))
                            Text("Memória de sessão (${scratchpad.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CrimsonBright)
                        }
                        InsetWell3d {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                scratchpad.entries.take(6).forEach { (k, v) ->
                                    Text(
                                        text = "$k = $v",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = IceSilver,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
