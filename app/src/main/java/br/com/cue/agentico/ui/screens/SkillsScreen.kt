package br.com.cue.agentico.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.SkillCatalog
import br.com.cue.agentico.core.SkillCategory
import br.com.cue.agentico.core.SkillManifest
import br.com.cue.agentico.ui.components.ActionButton3dCompact
import br.com.cue.agentico.ui.components.InsetWell3d
import br.com.cue.agentico.ui.components.MetricCell
import br.com.cue.agentico.ui.components.SculptedPanel
import br.com.cue.agentico.ui.model.AgentUiState
import br.com.cue.agentico.ui.model.AgentViewModel
import br.com.cue.agentico.ui.model.Buttons3dCatalog
import br.com.cue.agentico.ui.theme.AccentCyan
import br.com.cue.agentico.ui.theme.ConfirmEmerald
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.DisabledInk
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.PanelEdgeLight
import br.com.cue.agentico.ui.theme.PanelSurfacePress
import br.com.cue.agentico.ui.theme.WarningAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillsScreen(
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
    onOpenAssistantWithSkill: (SkillManifest) -> Unit = {},
) {
    var searchQuery by remember { mutableStateOf("") }
    val grantedIds = state.permissions.grantedPermissionIds()
    val totalCount = state.skills.size
    val enabledCount = state.skills.count { it.enabled }
    val approvalCount = state.skills.count { it.requiresApproval }
    val readyCount = state.skills.count { skill ->
        skill.enabled && skill.minimumPermissions.all { it in grantedIds }
    }

    val filteredSkills = remember(state.skills, state.selectedSkillCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.skills.filter { skill ->
            val catMatch = state.selectedSkillCategory == null || skill.category == state.selectedSkillCategory
            val qMatch = q.isEmpty() ||
                skill.titlePt.lowercase().contains(q) ||
                skill.id.lowercase().contains(q) ||
                skill.purpose.lowercase().contains(q) ||
                skill.category.labelPt.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SculptedPanel(highlightBorder = CrimsonPrimary.copy(alpha = 0.72f)) {
                Text(
                    text = "$totalCount Skills Modulares",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = LuminousWhite,
                )
                Text(
                    text = "Visão ao vivo · Autônomo · Playwright · REA · Cyber · OSINT · Blue/Purple defensivo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricCell(
                        label = "Ativas",
                        value = "$enabledCount/$totalCount",
                        accent = AccentCyan,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCell(
                        label = "Prontas",
                        value = "$readyCount",
                        accent = ConfirmEmerald,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCell(
                        label = "Aprovação",
                        value = "$approvalCount",
                        accent = WarningAmber,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar skill (ex.: Playwright, OSINT, REA, Blue...)") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = CrimsonBright)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpar busca", tint = IceSilver)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skills_search_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = state.selectedSkillCategory == null,
                            onClick = { viewModel.selectSkillCategory(null) },
                            label = { Text("Todas ($totalCount)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary.copy(alpha = 0.28f),
                                selectedLabelColor = LuminousWhite,
                            ),
                            modifier = Modifier.testTag("skill_cat_all"),
                        )
                    }
                    items(SkillCategory.entries) { category ->
                        val catCount = state.skills.count { it.category == category }
                        FilterChip(
                            selected = state.selectedSkillCategory == category,
                            onClick = { viewModel.selectSkillCategory(category) },
                            label = { Text("${category.labelPt} ($catCount)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary.copy(alpha = 0.28f),
                                selectedLabelColor = LuminousWhite,
                            ),
                            modifier = Modifier.testTag("skill_cat_${category.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionButton3dCompact(
                        label = "Ativar filtro",
                        icon = Icons.Rounded.DoneAll,
                        onClick = { viewModel.setSkillsEnabledForCategory(state.selectedSkillCategory, true) },
                        tint = ConfirmEmerald,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                        testTag = "skills_enable_category",
                    )
                    ActionButton3dCompact(
                        label = "Desativar filtro",
                        icon = Icons.Rounded.RemoveDone,
                        onClick = { viewModel.setSkillsEnabledForCategory(state.selectedSkillCategory, false) },
                        tint = MutedSteel,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                        testTag = "skills_disable_category",
                    )
                }
            }
        }

        if (filteredSkills.isEmpty()) {
            item {
                InsetWell3d {
                    Text(
                        text = "Nenhuma skill encontrada para \"$searchQuery\". Limpe a busca ou troque a categoria.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceSilver,
                    )
                }
            }
        } else {
            items(filteredSkills, key = { it.id }) { skill ->
                val effective = SkillCatalog.effectiveTools(
                    skill = skill,
                    taskAllowlist = skill.allowedTools.toSet(),
                    grantedPermissions = grantedIds,
                )
                val missingPerms = skill.minimumPermissions.filter { it !in grantedIds }
                val callable = skill.enabled && missingPerms.isEmpty()

                SculptedPanel(
                    highlightBorder = when {
                        !skill.enabled -> PanelEdgeLight.copy(alpha = 0.2f)
                        callable && skill.requiresApproval -> WarningAmber.copy(alpha = 0.55f)
                        callable -> ConfirmEmerald.copy(alpha = 0.52f)
                        else -> WarningAmber.copy(alpha = 0.45f)
                    },
                    cornerRadius = 16.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    brush = Brush.linearGradient(
                                        if (callable) listOf(AccentCyan.copy(alpha = 0.30f), PanelSurfacePress)
                                        else listOf(PanelSurfacePress, Color(0xFF0A0204)),
                                    ),
                                )
                                .border(
                                    1.dp,
                                    if (callable) AccentCyan.copy(alpha = 0.65f) else PanelEdgeLight.copy(alpha = 0.3f),
                                    RoundedCornerShape(12.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Buttons3dCatalog.iconFor(skill.id),
                                contentDescription = skill.titlePt,
                                tint = when {
                                    !skill.enabled -> DisabledInk
                                    callable -> AccentCyan
                                    else -> WarningAmber
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = skill.titlePt,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (skill.enabled) LuminousWhite else MutedSteel,
                            )
                            Text(
                                text = "${skill.category.labelPt} · ${skill.runtimeNote}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonBright.copy(alpha = if (skill.enabled) 0.9f else 0.45f),
                            )
                        }
                        Switch(
                            checked = skill.enabled,
                            onCheckedChange = { viewModel.toggleSkill(skill.id) },
                            modifier = Modifier.testTag("skill_toggle_${skill.id}"),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = skill.purpose,
                        style = MaterialTheme.typography.bodySmall,
                        color = IceSilver,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            color = PanelSurfacePress,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    !skill.enabled -> PanelEdgeLight.copy(alpha = 0.2f)
                                    callable -> ConfirmEmerald.copy(alpha = 0.55f)
                                    else -> WarningAmber.copy(alpha = 0.5f)
                                },
                            ),
                        ) {
                            Text(
                                text = when {
                                    !skill.enabled -> "Desativada"
                                    callable -> "Pronta (${effective.size} ferr.)"
                                    else -> "Falta: ${missingPerms.joinToString()}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    !skill.enabled -> DisabledInk
                                    callable -> ConfirmEmerald
                                    else -> WarningAmber
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        if (skill.requiresApproval) {
                            Surface(
                                color = Color(0xFF3B120C),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = "Aprovação explícita",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        skill.allowedTools.forEach { tool ->
                            Surface(
                                color = PanelSurfacePress,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = tool,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSteel,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    if (skill.promptTemplate.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ActionButton3dCompact(
                            label = "Usar no Assistente",
                            icon = Icons.AutoMirrored.Rounded.Send,
                            onClick = { onOpenAssistantWithSkill(skill) },
                            enabled = skill.enabled,
                            tint = CrimsonBright,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "skill_use_${skill.id}",
                        )
                    }
                }
            }
        }
    }
}
