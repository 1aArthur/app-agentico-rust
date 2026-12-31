package br.com.cue.agentico.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.SkillCategory
import br.com.cue.agentico.core.SkillManifest
import br.com.cue.agentico.ui.components.WhiteLightBorderFrame
import br.com.cue.agentico.ui.model.AgentUiState
import br.com.cue.agentico.ui.model.AgentViewModel
import br.com.cue.agentico.ui.screens.AssistantScreen
import br.com.cue.agentico.ui.screens.ExecutionZoneScreen
import br.com.cue.agentico.ui.screens.SettingsZoneScreen
import br.com.cue.agentico.ui.screens.SkillsScreen
import br.com.cue.agentico.ui.screens.SystemScreen
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonDim
import br.com.cue.agentico.ui.theme.CrimsonGlow
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.PanelSurface
import br.com.cue.agentico.ui.theme.PanelSurfacePress

enum class AgenteTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    EXECUTION("Execução", Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle, "nav_execution"),
    ASSISTANT("Assistente", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_assistant"),
    SETTINGS("Config", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings"),
    SKILLS("Skills", Icons.Rounded.Extension, Icons.Outlined.Extension, "nav_skills"),
    SYSTEM("Sistema", Icons.Rounded.MonitorHeart, Icons.Outlined.MonitorHeart, "nav_system"),
}

@Composable
fun AgenteApp(viewModel: AgentViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var currentTab by rememberSaveable { mutableStateOf(AgenteTab.EXECUTION) }
    val borderVisual = OverlayMachine.visualFor(
        state = state.overlayState,
        reduceMotion = state.reduceMotion || state.sensitiveScreen,
        configuredBorderDp = state.assistantConfig.borderWidthDp,
    )

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(3_500L)
            viewModel.dismissBanner()
        }
    }

    WhiteLightBorderFrame(
        visual = borderVisual,
        suspended = state.sensitiveScreen,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            if (useRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = PanelSurfacePress.copy(alpha = 0.96f),
                        contentColor = LuminousWhite,
                        modifier = Modifier.drawBehind {
                            drawLine(
                                brush = Brush.verticalGradient(
                                    listOf(Color.Transparent, CrimsonPrimary.copy(alpha = 0.65f), Color.Transparent),
                                ),
                                start = Offset(size.width - 1f, 0f),
                                end = Offset(size.width - 1f, size.height),
                                strokeWidth = 2f,
                            )
                        },
                    ) {
                        AgenteTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected && !state.reduceMotion) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CrimsonBright,
                                    selectedTextColor = LuminousWhite,
                                    indicatorColor = CrimsonDim,
                                    unselectedIconColor = MutedSteel,
                                    unselectedTextColor = MutedSteel,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(modifier = Modifier.widthIn(max = 760.dp)) {
                                TabContent(
                                    tab = currentTab,
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = innerPadding,
                                    onOpenSkillCategory = { category ->
                                        viewModel.selectSkillCategory(category)
                                        currentTab = AgenteTab.SKILLS
                                    },
                                    onOpenAssistantWithSkill = { skill ->
                                        viewModel.activateSkillInAssistant(skill)
                                        currentTab = AgenteTab.ASSISTANT
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(PanelSurface.copy(alpha = 0.96f), Color(0xFF0A0204)),
                                    ),
                                ),
                        ) {
                            // Linha especular superior 3D da barra de navegação
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Transparent,
                                                CrimsonGlow.copy(alpha = 0.8f),
                                                LuminousWhite.copy(alpha = 0.3f),
                                                CrimsonGlow.copy(alpha = 0.8f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )
                            NavigationBar(
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                            ) {
                                AgenteTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (!selected && !state.reduceMotion) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            currentTab = tab
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CrimsonBright,
                                            selectedTextColor = LuminousWhite,
                                            indicatorColor = CrimsonDim,
                                            unselectedIconColor = MutedSteel,
                                            unselectedTextColor = MutedSteel,
                                        ),
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    TabContent(
                        tab = currentTab,
                        state = state,
                        viewModel = viewModel,
                        contentPadding = innerPadding,
                        onOpenSkillCategory = { category ->
                            viewModel.selectSkillCategory(category)
                            currentTab = AgenteTab.SKILLS
                        },
                        onOpenAssistantWithSkill = { skill ->
                            viewModel.activateSkillInAssistant(skill)
                            currentTab = AgenteTab.ASSISTANT
                        },
                    )
                }
            }

            // Toast 3D flutuante auto-dispensável para feedback instantâneo em qualquer aba
            val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
            AnimatedVisibility(
                visible = state.statusBanner != null,
                enter = slideInVertically(tween(240)) { -it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset + 10.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 520.dp),
            ) {
                state.statusBanner?.let { banner ->
                    Surface(
                        color = Color(0xF024060D),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, CrimsonGlow.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = CrimsonGlow.copy(alpha = 0.45f))
                            .clickable { viewModel.dismissBanner() }
                            .testTag("global_status_toast"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = CrimsonBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LuminousWhite,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dispensar aviso",
                                tint = MutedSteel,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    tab: AgenteTab,
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
    onOpenSkillCategory: (SkillCategory?) -> Unit,
    onOpenAssistantWithSkill: (SkillManifest) -> Unit,
) {
    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            if (state.reduceMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                val forward = targetState.ordinal >= initialState.ordinal
                val enterOffset: (Int) -> Int = { width -> if (forward) width / 8 else -width / 8 }
                val exitOffset: (Int) -> Int = { width -> if (forward) -width / 10 else width / 10 }
                (slideInHorizontally(tween(280, easing = FastOutSlowInEasing), enterOffset) +
                    fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(280, easing = FastOutSlowInEasing))) togetherWith
                    (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing), exitOffset) +
                        fadeOut(tween(170, easing = FastOutSlowInEasing)))
            }
        },
        label = "tab_transition_3d",
    ) { targetTab ->
        when (targetTab) {
            AgenteTab.EXECUTION -> ExecutionZoneScreen(state, viewModel, contentPadding, onOpenSkillCategory)
            AgenteTab.ASSISTANT -> AssistantScreen(state, viewModel, contentPadding)
            AgenteTab.SETTINGS -> SettingsZoneScreen(state, viewModel, contentPadding)
            AgenteTab.SKILLS -> SkillsScreen(state, viewModel, contentPadding, onOpenAssistantWithSkill)
            AgenteTab.SYSTEM -> SystemScreen(state, viewModel, contentPadding)
        }
    }
}
