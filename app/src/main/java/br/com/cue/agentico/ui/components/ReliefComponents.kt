package br.com.cue.agentico.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.AssistantVisualState
import br.com.cue.agentico.core.OverlayVisual
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.model.ButtonVisualState
import br.com.cue.agentico.ui.model.Buttons3dCatalog
import br.com.cue.agentico.ui.theme.ConfirmEdge
import br.com.cue.agentico.ui.theme.ConfirmEmerald
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonDim
import br.com.cue.agentico.ui.theme.CrimsonGlow
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.DestructiveSurface
import br.com.cue.agentico.ui.theme.DisabledInk
import br.com.cue.agentico.ui.theme.DisabledSurface
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.PanelEdgeLight
import br.com.cue.agentico.ui.theme.PanelEdgeShadow
import br.com.cue.agentico.ui.theme.PanelSurface
import br.com.cue.agentico.ui.theme.PanelSurfaceHigh
import br.com.cue.agentico.ui.theme.PanelSurfacePress
import br.com.cue.agentico.ui.theme.SceneVoid
import br.com.cue.agentico.ui.theme.WarningAmber
import kotlinx.coroutines.delay

/**
 * Moldura 3D periférica full-vermelho com atmosfera animada, orbes carmesim
 * em deriva e grade de perspectiva 3D no horizonte inferior. Zero azul/verde.
 */
@Composable
fun WhiteLightBorderFrame(
    visual: OverlayVisual,
    suspended: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val animate = visual.animated && !suspended
    val infiniteTransition = rememberInfiniteTransition(label = "red_3d_atmosphere")

    val pulseFactor by if (animate) {
        infiniteTransition.animateFloat(
            initialValue = 0.65f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "border_alpha",
        )
    } else {
        remember { mutableFloatStateOf(if (suspended) 0.35f else 0.85f) }
    }

    val driftProgress by if (animate) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bg_drift",
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val gridScroll by if (animate) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "grid_scroll",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val borderColor = when {
        suspended -> WarningAmber.copy(alpha = 0.65f)
        visual.doubleBorder -> CrimsonBright.copy(alpha = 0.94f * pulseFactor)
        else -> CrimsonGlow.copy(alpha = ((visual.brightnessScale * 0.54f).coerceIn(0.34f, 0.95f)) * pulseFactor)
    }
    val glowColor = if (suspended) {
        WarningAmber.copy(alpha = 0.14f)
    } else {
        CrimsonPrimary.copy(alpha = 0.28f * pulseFactor)
    }
    val borderWidthDp = visual.borderDp.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF1D040A), SceneVoid, Color(0xFF160308)),
                ),
            )
            .drawBehind {
                val topGlowX = size.width * (0.22f + 0.56f * driftProgress)
                val topGlowY = size.height * (0.10f + 0.09f * (1f - driftProgress))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonPrimary.copy(alpha = if (suspended) 0.08f else 0.26f * pulseFactor),
                            Color.Transparent,
                        ),
                        center = Offset(topGlowX, topGlowY),
                        radius = size.width * 0.88f,
                    ),
                    center = Offset(topGlowX, topGlowY),
                    radius = size.width * 0.88f,
                )
                val botGlowX = size.width * (0.82f - 0.56f * driftProgress)
                val botGlowY = size.height * (0.84f - 0.1f * driftProgress)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonDim.copy(alpha = 0.52f),
                            Color.Transparent,
                        ),
                        center = Offset(botGlowX, botGlowY),
                        radius = size.width * 0.80f,
                    ),
                    center = Offset(botGlowX, botGlowY),
                    radius = size.width * 0.80f,
                )

                // Grade de perspectiva 3D sutil no piso inferior
                val horizonY = size.height * 0.72f
                val floorHeight = size.height - horizonY
                val vanishX = size.width * 0.5f
                val vLines = 10
                for (i in -vLines / 2..vLines / 2) {
                    val spreadX = vanishX + i * (size.width * 0.22f)
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrimsonPrimary.copy(alpha = 0.11f * pulseFactor),
                            ),
                            startY = horizonY,
                            endY = size.height,
                        ),
                        start = Offset(vanishX + i * (size.width * 0.045f), horizonY),
                        end = Offset(spreadX, size.height),
                        strokeWidth = 1.2f,
                    )
                }
                val hLines = 7
                for (i in 0 until hLines) {
                    val t = ((i + gridScroll) / hLines.toFloat()).coerceIn(0f, 1f)
                    val eased = t * t
                    val y = horizonY + eased * floorHeight
                    drawLine(
                        color = CrimsonPrimary.copy(alpha = (0.04f + eased * 0.12f) * pulseFactor),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.2f,
                    )
                }
            },
    ) {
        content()
        // Anel periférico luminoso carmesim com halo 3D
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val strokePx = borderWidthDp.toPx()
                    val inset = strokePx / 2f
                    val corner = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                    drawRoundRect(
                        color = glowColor,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = corner,
                        style = Stroke(width = strokePx * 2.5f, cap = StrokeCap.Round),
                    )
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = corner,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    if (visual.doubleBorder) {
                        val innerGap = strokePx * 1.95f
                        drawRoundRect(
                            color = LuminousWhite.copy(alpha = 0.48f * pulseFactor),
                            topLeft = Offset(inset + innerGap, inset + innerGap),
                            size = Size(size.width - strokePx - innerGap * 2f, size.height - strokePx - innerGap * 2f),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(width = (strokePx * 0.48f).coerceAtLeast(2f), cap = StrokeCap.Round),
                        )
                    }
                },
        )
    }
}

/**
 * Entrada 3D escalonada com glide vertical, fade e inclinação de perspectiva
 * assentando suavemente em plano frontal.
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            visible = true
        } else {
            delay((index * 65L).coerceAtMost(390L))
            visible = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) tween(0) else tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "entrance_alpha",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 42f,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.76f, stiffness = 340f),
        label = "entrance_y",
    )
    val rotX by animateFloatAsState(
        targetValue = if (visible) 0f else 13f,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = 320f),
        label = "entrance_rotx",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.94f,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = 380f),
        label = "entrance_scale",
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY
            rotationX = rotX
            scaleX = scale
            scaleY = scale
            cameraDistance = 14f * density
        },
    ) {
        content()
    }
}

/**
 * Painel esculpido 3D: base extrudada em obsidiana escura (lip), sombra carmesim,
 * reflexo metálico diagonal e borda especular no topo.
 */
@Composable
fun SculptedPanel(
    modifier: Modifier = Modifier,
    highlightBorder: Color = CrimsonPrimary.copy(alpha = 0.65f),
    cornerRadius: Dp = 20.dp,
    elevationLip: Dp = 5.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = CrimsonPrimary.copy(alpha = 0.36f),
                spotColor = Color.Black,
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF28080F), Color(0xFF0A0204)),
                ),
            )
            .padding(bottom = elevationLip),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(PanelSurfaceHigh, PanelSurface, PanelSurfacePress),
                        start = Offset(0f, 0f),
                        end = Offset(480f, 880f),
                    ),
                )
                .drawBehind {
                    // Reflexo diagonal sutil de superfície polida
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                CrimsonBright.copy(alpha = 0.08f),
                                Color.Transparent,
                                Color.Transparent,
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width * 0.65f, size.height * 0.55f),
                        ),
                    )
                }
                .drawWithContent {
                    drawContent()
                    // Linha especular fina no chanfro superior
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                LuminousWhite.copy(alpha = 0.35f),
                                highlightBorder.copy(alpha = 0.72f),
                                Color.Transparent,
                            ),
                        ),
                        start = Offset(24.dp.toPx(), 1.dp.toPx()),
                        end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 1.6f,
                    )
                }
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            highlightBorder,
                            PanelEdgeLight.copy(alpha = 0.42f),
                            PanelEdgeShadow.copy(alpha = 0.9f),
                        ),
                    ),
                    shape = shape,
                )
                .padding(16.dp),
            content = content,
        )
    }
}

/**
 * Cavidade 3D rebaixada (efeito côncavo) para leituras, previews, pad de gesto e chat.
 */
@Composable
fun InsetWell3d(
    modifier: Modifier = Modifier,
    borderColor: Color = CrimsonPrimary.copy(alpha = 0.34f),
    cornerRadius: Dp = 14.dp,
    fillColor: Color = PanelSurfacePress,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF070103), fillColor, Color(0xFF1A060B)),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.85f), borderColor),
                ),
                shape = shape,
            )
            .padding(12.dp),
        content = content,
    )
}

/**
 * Palco 3D cinematográfico para o topo da tela inicial com grade de perspectiva,
 * varredura laser carmesim, partículas em ascensão e logo 3D flutuante.
 */
@Composable
fun HeroStage3d(
    visualState: AssistantVisualState,
    reduceMotion: Boolean,
    title: String,
    subtitle: String,
    statusText: String,
    statusDotColor: Color,
    modifier: Modifier = Modifier,
    extraContent: @Composable ColumnScope.() -> Unit = {},
) {
    val animate = !reduceMotion
    val infinite = rememberInfiniteTransition(label = "hero_stage_3d")

    val scanX by if (animate) {
        infinite.animateFloat(
            initialValue = -0.2f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "hero_scan",
        )
    } else {
        remember { mutableFloatStateOf(-1f) }
    }

    val emberPhase by if (animate) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "hero_embers",
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 22.dp,
                shape = shape,
                ambientColor = CrimsonGlow.copy(alpha = 0.45f),
                spotColor = Color.Black,
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF330812), Color(0xFF140307)),
                ),
            )
            .padding(bottom = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF340A15), Color(0xFF160409), Color(0xFF0A0204)),
                        start = Offset(0f, 0f),
                        end = Offset(600f, 600f),
                    ),
                )
                .drawBehind {
                    // Halo central atrás do logo 3D
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CrimsonGlow.copy(alpha = 0.34f),
                                CrimsonDim.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.24f, size.height * 0.32f),
                            radius = size.width * 0.56f,
                        ),
                        center = Offset(size.width * 0.24f, size.height * 0.32f),
                        radius = size.width * 0.56f,
                    )

                    // Brasas / partículas sutis flutuando
                    if (animate) {
                        val seeds = listOf(0.12f, 0.28f, 0.45f, 0.62f, 0.78f, 0.90f)
                        seeds.forEachIndexed { idx, sx ->
                            val py = ((1f - ((emberPhase + idx * 0.19f) % 1f)) * size.height)
                            val px = size.width * sx
                            val alpha = (0.15f + 0.35f * (1f - (py / size.height))).coerceIn(0f, 0.5f)
                            drawCircle(
                                color = if (idx % 2 == 0) CrimsonBright.copy(alpha = alpha) else WarningAmber.copy(alpha = alpha * 0.8f),
                                radius = (2.2f + (idx % 3) * 1.1f).dp.toPx() * 0.5f,
                                center = Offset(px, py),
                            )
                        }
                    }

                    // Feixe luminoso carmesim varrendo o card 3D
                    if (animate && scanX >= -0.2f) {
                        val beamCenter = size.width * scanX
                        val beamWidth = size.width * 0.28f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CrimsonBright.copy(alpha = 0.16f),
                                    LuminousWhite.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                                start = Offset(beamCenter - beamWidth, 0f),
                                end = Offset(beamCenter + beamWidth, size.height * 0.5f),
                            ),
                        )
                    }

                    // Reflexo superior tipo vidro temperado 3D
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                LuminousWhite.copy(alpha = 0.5f),
                                CrimsonBright.copy(alpha = 0.85f),
                                Color.Transparent,
                            ),
                        ),
                        start = Offset(22.dp.toPx(), 1.5.dp.toPx()),
                        end = Offset(size.width - 22.dp.toPx(), 1.5.dp.toPx()),
                        strokeWidth = 2.2f,
                    )
                }
                .border(
                    width = 1.2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            statusDotColor.copy(alpha = 0.78f),
                            CrimsonPrimary.copy(alpha = 0.42f),
                            Color(0xFF0A0204),
                        ),
                    ),
                    shape = shape,
                )
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CursorAgentLogo(
                    visualState = visualState,
                    reduceMotion = reduceMotion,
                    size = 90.dp,
                    floatingMotion = true,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = LuminousWhite,
                        maxLines = 2,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = IceSilver.copy(alpha = 0.82f),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    StatusPill(
                        text = statusText,
                        dotColor = statusDotColor,
                        animated = animate,
                    )
                }
            }
            extraContent()
        }
    }
}

/**
 * Botão 3D full-vermelho com extrusão real, chanfro luminoso superior e física de pressão spring.
 */
@Composable
fun ReliefButton3d(
    label: String,
    icon: ImageVector,
    kind: ButtonKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    awaitingConfirmation: Boolean = false,
    reduceMotion: Boolean = false,
    minHeight: Dp = if (kind == ButtonKind.DESTRUCTIVE) 54.dp else 60.dp,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val visualState = when {
        !enabled -> ButtonVisualState.DISABLED
        isPressed -> ButtonVisualState.PRESSED
        awaitingConfirmation -> ButtonVisualState.AWAITING_CONFIRMATION
        else -> ButtonVisualState.IDLE
    }

    val depthFraction = Buttons3dCatalog.reliefDepth(visualState, reduceMotion)
    val animatedLip by animateDpAsState(
        targetValue = if (reduceMotion) 4.dp else (depthFraction * 13f).dp.coerceIn(1.dp, 7.dp),
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = 760f),
        label = "relief_lip",
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (!reduceMotion && isPressed && enabled) 0.96f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.62f, stiffness = 700f),
        label = "btn_scale",
    )
    val pressOffset = if (!reduceMotion && isPressed && enabled) 3.dp else 0.dp

    val topColor = when {
        !enabled -> DisabledSurface
        kind == ButtonKind.CONFIRM -> Color(0xFF961229)
        kind == ButtonKind.DESTRUCTIVE -> Color(0xFF690A17)
        awaitingConfirmation -> Color(0xFFA81931)
        else -> Color(0xFF47121E)
    }
    val bottomColor = when {
        !enabled -> DisabledSurface
        kind == ButtonKind.CONFIRM -> Color(0xFF4D0714)
        kind == ButtonKind.DESTRUCTIVE -> DestructiveSurface
        else -> Color(0xFF1F070D)
    }
    val rimColor = when {
        !enabled -> PanelEdgeLight.copy(alpha = 0.18f)
        kind == ButtonKind.CONFIRM -> ConfirmEdge.copy(alpha = 0.9f)
        kind == ButtonKind.DESTRUCTIVE -> DestructiveEdge.copy(alpha = 0.82f)
        awaitingConfirmation -> CrimsonBright.copy(alpha = 0.98f)
        else -> CrimsonPrimary.copy(alpha = 0.68f)
    }
    val lipShadowColor = when {
        !enabled -> Color(0xFF0A0305)
        kind == ButtonKind.CONFIRM -> Color(0xFF2B030B)
        kind == ButtonKind.DESTRUCTIVE -> Color(0xFF260208)
        else -> Color(0xFF090204)
    }
    val contentTint = when {
        !enabled -> DisabledInk
        kind == ButtonKind.CONFIRM -> LuminousWhite
        kind == ButtonKind.DESTRUCTIVE -> DestructiveEdge
        else -> CrimsonBright
    }
    val shape = when (kind) {
        ButtonKind.DESTRUCTIVE -> RoundedCornerShape(12.dp)
        ButtonKind.CONFIRM -> RoundedCornerShape(18.dp)
        ButtonKind.ROUTINE -> RoundedCornerShape(15.dp)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
            }
            .shadow(
                elevation = if (enabled && !isPressed) 10.dp else 2.dp,
                shape = shape,
                ambientColor = if (kind == ButtonKind.CONFIRM) CrimsonGlow.copy(alpha = 0.45f) else CrimsonPrimary.copy(alpha = 0.25f),
                spotColor = Color.Black,
            )
            .heightIn(min = minHeight)
            .clip(shape)
            .background(lipShadowColor)
            .padding(bottom = animatedLip)
            .semantics { contentDescription = label }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight - 4.dp)
                .offset(y = pressOffset)
                .clip(shape)
                .background(
                    brush = Brush.verticalGradient(colors = listOf(topColor, bottomColor)),
                )
                .drawBehind {
                    if (enabled) {
                        // Faixa especular glossy no topo da tecla 3D
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    LuminousWhite.copy(alpha = if (kind == ButtonKind.CONFIRM) 0.22f else 0.10f),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = size.height * 0.42f,
                            ),
                        )
                    }
                }
                .border(
                    BorderStroke(
                        width = if (kind == ButtonKind.CONFIRM || awaitingConfirmation) 1.5.dp else 1.dp,
                        color = rimColor,
                    ),
                    shape = shape,
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(color = CrimsonBright.copy(alpha = 0.42f)),
                    onClick = {
                        if (!reduceMotion) {
                            val type = if (kind == ButtonKind.DESTRUCTIVE || kind == ButtonKind.CONFIRM) {
                                HapticFeedbackType.LongPress
                            } else {
                                HapticFeedbackType.TextHandleMove
                            }
                            haptic.performHapticFeedback(type)
                        }
                        onClick()
                    },
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    contentTint.copy(alpha = if (enabled) 0.28f else 0.06f),
                                    Color.Black.copy(alpha = 0.25f),
                                ),
                            ),
                        )
                        .border(1.dp, contentTint.copy(alpha = if (enabled) 0.42f else 0.1f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enabled) LuminousWhite else DisabledInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabled) IceSilver.copy(alpha = 0.85f) else DisabledInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Botão 3D compacto (mínimo 48dp de toque) para substituir OutlinedButtons planos.
 */
@Composable
fun ActionButton3dCompact(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = CrimsonBright,
    fillTop: Color = Color(0xFF3A0E18),
    fillBottom: Color = Color(0xFF1A060B),
    enabled: Boolean = true,
    reduceMotion: Boolean = false,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && isPressed && enabled) 0.95f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.65f, stiffness = 750f),
        label = "compact_scale",
    )
    val lip = if (!reduceMotion && isPressed && enabled) 1.dp else 3.dp
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Color(0xFF090204))
            .padding(bottom = lip)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 45.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(if (enabled) fillTop else DisabledSurface, if (enabled) fillBottom else DisabledSurface)))
                .border(1.dp, if (enabled) tint.copy(alpha = 0.62f) else PanelEdgeLight.copy(alpha = 0.2f), shape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(color = tint.copy(alpha = 0.35f)),
                    onClick = {
                        if (!reduceMotion) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onClick()
                    },
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) tint else DisabledInk,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) LuminousWhite else DisabledInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    dotColor: Color,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "pill_pulse")
    val dotAlpha by if (animated) {
        infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 980, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot_alpha",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    Surface(
        modifier = modifier.shadow(6.dp, RoundedCornerShape(50), ambientColor = dotColor.copy(alpha = 0.4f)),
        color = Color(0xFF140408),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.72f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.25f * dotAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = dotAlpha)),
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LuminousWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(CrimsonBright, CrimsonDim))),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LuminousWhite,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun MetricCell(
    label: String,
    value: String,
    accent: Color = ConfirmEmerald,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    InsetWell3d(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.42f),
        cornerRadius = 12.dp,
    ) {
        Column {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (slideInVertically { it / 2 } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically { -it / 2 } + fadeOut(tween(180))) using
                            SizeTransform(clip = false)
                    }
                },
                label = "metric_roll",
            ) { target ->
                Text(
                    text = target,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Medidor 3D esculpido em relevo côncavo com barra luminosa carmesim e reflexo especular.
 */
@Composable
fun ReadinessMeter3d(
    label: String,
    progress: Float,
    detail: String,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "readiness_progress",
    )
    val percent = (animatedProgress * 100f).toInt().coerceIn(0, 100)
    val barColor = if (clamped >= 0.99f) CrimsonBright else if (clamped >= 0.5f) CrimsonGlow else WarningAmber

    InsetWell3d(
        modifier = modifier,
        borderColor = barColor.copy(alpha = 0.45f),
        cornerRadius = 14.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = IceSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = barColor,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0A0204))
                    .border(1.dp, PanelEdgeShadow.copy(alpha = 0.9f), RoundedCornerShape(50)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(CrimsonDim, CrimsonPrimary, barColor, LuminousWhite.copy(alpha = 0.85f)),
                            ),
                        )
                        .drawBehind {
                            drawLine(
                                color = LuminousWhite.copy(alpha = 0.42f),
                                start = Offset(4f, 2f),
                                end = Offset((size.width - 4f).coerceAtLeast(4f), 2f),
                                strokeWidth = 1.6f,
                                cap = StrokeCap.Round,
                            )
                        },
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

