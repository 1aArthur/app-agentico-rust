package br.com.cue.agentico.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.AssistantVisualState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CrimsonCore = Color(0xFFDC143C)
private val CrimsonVivid = Color(0xFFFF1E3C)
private val CrimsonBright = Color(0xFFFF526B)
private val CrimsonEmber = Color(0xFFFF6E4A)
private val CrimsonDark = Color(0xFF520814)
private val CrimsonWall = Color(0xFF3A0610)
private val CrimsonWallDeep = Color(0xFF1F0308)
private val CursorObsidianTop = Color(0xFF341219)
private val CursorObsidianMid = Color(0xFF18060A)
private val CursorObsidianDeep = Color(0xFF090204)
private val CursorSpecular = Color(0xFFFFB2BC)

/**
 * Logo original tridimensional: cursor preto-obsidiana chanfrado com extrusão 3D real,
 * sombra de contato dinâmica, órbitas elípticas inclinadas com fóton em movimento,
 * núcleo rubi pulsante e inclinação de perspectiva suave. Zero azul, zero verde.
 */
@Composable
fun CursorAgentLogo(
    visualState: AssistantVisualState = AssistantVisualState.IDLE,
    reduceMotion: Boolean = false,
    size: Dp = 64.dp,
    floatingMotion: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val staticState = visualState == AssistantVisualState.PAUSED || visualState == AssistantVisualState.CANCELLED
    val animate = !reduceMotion && !staticState
    val infinite = rememberInfiniteTransition(label = "cursor_logo_3d")

    val pulse by if (animate) {
        infinite.animateFloat(
            initialValue = 0.68f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (visualState) {
                        AssistantVisualState.LISTENING, AssistantVisualState.SPEAKING -> 640
                        AssistantVisualState.THINKING, AssistantVisualState.EXECUTING, AssistantVisualState.TRANSCRIBING -> 920
                        else -> 1600
                    },
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cursor_pulse",
        )
    } else {
        remember { mutableFloatStateOf(0.9f) }
    }

    val orbitDeg by if (animate) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (visualState) {
                        AssistantVisualState.THINKING, AssistantVisualState.EXECUTING, AssistantVisualState.TRANSCRIBING -> 1900
                        else -> 4400
                    },
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cursor_orbit",
        )
    } else {
        remember { mutableFloatStateOf(40f) }
    }

    val bobFraction by if (animate && floatingMotion) {
        infinite.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cursor_bob",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val tiltX by if (animate && floatingMotion) {
        infinite.animateFloat(
            initialValue = -8f,
            targetValue = 8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cursor_tilt_x",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val tiltY by if (animate && floatingMotion) {
        infinite.animateFloat(
            initialValue = -12f,
            targetValue = 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cursor_tilt_y",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val rippleProgress by if (animate) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cursor_ripple",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val ringColor = when (visualState) {
        AssistantVisualState.LISTENING -> CrimsonBright
        AssistantVisualState.TRANSCRIBING -> CrimsonEmber
        AssistantVisualState.THINKING -> CrimsonVivid
        AssistantVisualState.EXECUTING -> CrimsonBright
        AssistantVisualState.WAITING_APPROVAL -> CrimsonEmber
        AssistantVisualState.SPEAKING -> CrimsonVivid
        AssistantVisualState.PAUSED -> Color(0xFF8C5A64)
        AssistantVisualState.CANCELLED -> Color(0xFF6B3942)
        AssistantVisualState.COMPLETED -> CrimsonBright
        AssistantVisualState.ERROR -> Color(0xFFFF1744)
        AssistantVisualState.IDLE -> CrimsonCore
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = bobFraction * 4.dp.toPx()
                rotationX = tiltX
                rotationY = tiltY
                cameraDistance = 12f * density
            }
            .semantics { contentDescription = "Logo 3D do assistente: cursor preto e carmesim (${visualState.labelPt})" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h * 0.48f
            val outerR = minOf(w, h) * 0.41f

            // Sombra de contato dinâmica no piso (reduz conforme o cursor sobe)
            val shadowScale = 1f - bobFraction * 0.12f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrimsonDark.copy(alpha = 0.65f * shadowScale),
                        Color.Black.copy(alpha = 0.55f * shadowScale),
                        Color.Transparent,
                    ),
                    center = Offset(cx, h * 0.90f),
                    radius = outerR * 0.9f * shadowScale,
                ),
                topLeft = Offset(cx - outerR * 0.78f * shadowScale, h * 0.85f),
                size = Size(outerR * 1.56f * shadowScale, h * 0.11f),
            )

            // Onda expansiva radar vermelha
            if (animate) {
                drawCircle(
                    color = ringColor.copy(alpha = (1f - rippleProgress) * 0.42f),
                    radius = outerR * (0.86f + rippleProgress * 0.42f),
                    center = Offset(cx, cy),
                    style = Stroke(width = (w * 0.025f).coerceAtLeast(1.4f)),
                )
            }

            // Medalhão traseiro esférico obsidiana-carmesim com iluminação de estúdio
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3B0D18), Color(0xFF170409), Color.Black),
                    center = Offset(cx * 0.76f, cy * 0.68f),
                    radius = outerR * 1.32f,
                ),
                radius = outerR,
                center = Offset(cx, cy),
            )

            // Aro externo chanfrado do medalhão
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        ringColor.copy(alpha = 0.82f * pulse),
                        CrimsonDark.copy(alpha = 0.4f),
                        Color(0xFF0A0204),
                    ),
                    start = Offset(cx - outerR, cy - outerR),
                    end = Offset(cx + outerR, cy + outerR),
                ),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = (w * 0.032f).coerceAtLeast(1.6f)),
            )

            // Órbita elíptica 3D inclinada (metade traseira)
            rotate(degrees = -26f, pivot = Offset(cx, cy)) {
                drawOval(
                    color = ringColor.copy(alpha = 0.48f * pulse),
                    topLeft = Offset(cx - outerR * 1.12f, cy - outerR * 0.42f),
                    size = Size(outerR * 2.24f, outerR * 0.84f),
                    style = Stroke(width = (w * 0.026f).coerceAtLeast(1.4f)),
                )
            }

            // Arco de varredura luminoso ao redor do medalhão
            rotate(degrees = orbitDeg, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            ringColor.copy(alpha = 0.98f * pulse),
                            Color.Transparent,
                            CrimsonBright.copy(alpha = 0.88f * pulse),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                    ),
                    radius = outerR * 0.92f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (w * 0.042f).coerceAtLeast(1.8f), cap = StrokeCap.Round),
                )
            }

            // Extrusão 3D do cursor (camadas de espessura traseira dando volume real)
            val wallLayers = 4
            for (layer in wallLayers downTo 1) {
                val dx = w * (0.011f * layer)
                val dy = h * (0.014f * layer)
                val wallColor = if (layer == wallLayers) CrimsonWallDeep else CrimsonWall
                drawPath(
                    path = buildCursorPath(w, h, offsetX = dx, offsetY = dy),
                    color = wallColor,
                )
            }

            // Borda inferior da extrusão (rim-light vermelho profundo)
            drawPath(
                path = buildCursorPath(w, h, offsetX = w * 0.044f, offsetY = h * 0.056f),
                color = ringColor.copy(alpha = 0.35f),
                style = Stroke(
                    width = (w * 0.024f).coerceAtLeast(1.1f),
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round,
                ),
            )

            // Face frontal principal do cursor preto-obsidiana chanfrado
            val facePath = buildCursorPath(w, h, offsetX = 0f, offsetY = 0f)
            drawPath(
                path = facePath,
                brush = Brush.linearGradient(
                    colors = listOf(CursorObsidianTop, CursorObsidianMid, CursorObsidianDeep),
                    start = Offset(w * 0.25f, h * 0.18f),
                    end = Offset(w * 0.72f, h * 0.78f),
                ),
            )

            // Borda neon carmesim da face frontal
            drawPath(
                path = facePath,
                color = ringColor,
                style = Stroke(
                    width = (w * 0.040f).coerceAtLeast(1.7f),
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round,
                ),
            )

            // Faceta especular superior (sensação de metal escovado chanfrado)
            val facetPath = Path().apply {
                moveTo(w * 0.31f, h * 0.24f)
                lineTo(w * 0.63f, h * 0.45f)
                lineTo(w * 0.43f, h * 0.50f)
                close()
            }
            drawPath(
                path = facetPath,
                brush = Brush.linearGradient(
                    colors = listOf(CursorSpecular.copy(alpha = 0.48f), Color.Transparent),
                    start = Offset(w * 0.31f, h * 0.24f),
                    end = Offset(w * 0.58f, h * 0.48f),
                ),
            )

            // Núcleo rubi facetado dentro da espinha do cursor
            val rubyPath = Path().apply {
                moveTo(w * 0.35f, h * 0.28f)
                lineTo(w * 0.47f, h * 0.46f)
                lineTo(w * 0.38f, h * 0.51f)
                close()
            }
            drawPath(
                path = rubyPath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        CursorSpecular.copy(alpha = 0.95f * pulse),
                        CrimsonBright.copy(alpha = 0.95f * pulse),
                        CrimsonVivid.copy(alpha = 0.85f * pulse),
                    ),
                    center = Offset(w * 0.39f, h * 0.41f),
                    radius = w * 0.14f,
                ),
            )

            // Fóton brilhante orbitando a elipse 3D inclinada
            drawOrbitingPhoton(
                cx = cx,
                cy = cy,
                rx = outerR * 1.12f,
                ry = outerR * 0.42f,
                angleDeg = orbitDeg,
                tiltDeg = -26f,
                color = CrimsonBright.copy(alpha = pulse),
                radius = (w * 0.036f).coerceAtLeast(2.2f),
            )
        }
    }
}

private fun buildCursorPath(w: Float, h: Float, offsetX: Float, offsetY: Float): Path =
    Path().apply {
        moveTo(w * 0.28f + offsetX, h * 0.19f + offsetY)
        lineTo(w * 0.72f + offsetX, h * 0.48f + offsetY)
        lineTo(w * 0.52f + offsetX, h * 0.54f + offsetY)
        lineTo(w * 0.60f + offsetX, h * 0.73f + offsetY)
        lineTo(w * 0.48f + offsetX, h * 0.78f + offsetY)
        lineTo(w * 0.40f + offsetX, h * 0.58f + offsetY)
        lineTo(w * 0.27f + offsetX, h * 0.69f + offsetY)
        close()
    }

private fun DrawScope.drawOrbitingPhoton(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    angleDeg: Float,
    tiltDeg: Float,
    color: Color,
    radius: Float,
) {
    val rad = angleDeg * (PI / 180.0)
    val tiltRad = tiltDeg * (PI / 180.0)
    val lx = (rx * cos(rad)).toFloat()
    val ly = (ry * sin(rad)).toFloat()
    val px = cx + (lx * cos(tiltRad) - ly * sin(tiltRad)).toFloat()
    val py = cy + (lx * sin(tiltRad) + ly * cos(tiltRad)).toFloat()
    drawCircle(
        color = color.copy(alpha = 0.35f),
        radius = radius * 2.4f,
        center = Offset(px, py),
    )
    drawCircle(
        color = CursorSpecular,
        radius = radius,
        center = Offset(px, py),
    )
}
