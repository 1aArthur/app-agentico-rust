package br.com.cue.agentico.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AgenteRedScheme = darkColorScheme(
    primary = CrimsonGlow,
    onPrimary = LuminousWhite,
    primaryContainer = CrimsonDim,
    onPrimaryContainer = LuminousWhite,
    secondary = CrimsonBright,
    onSecondary = SceneVoid,
    secondaryContainer = ConfirmSurface,
    onSecondaryContainer = ConfirmEdge,
    tertiary = WarningAmber,
    onTertiary = SceneVoid,
    tertiaryContainer = WarningSurface,
    onTertiaryContainer = WarningAmber,
    error = DestructiveCrimson,
    onError = LuminousWhite,
    errorContainer = DestructiveSurface,
    onErrorContainer = DestructiveEdge,
    background = SceneVoid,
    onBackground = LuminousWhite,
    surface = PanelSurface,
    onSurface = LuminousWhite,
    surfaceVariant = PanelSurfaceHigh,
    onSurfaceVariant = IceSilver,
    outline = PanelEdgeLight,
    outlineVariant = PanelSurfacePress,
)

private val AgenteShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun AgenteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AgenteRedScheme,
        typography = AgenteTypography,
        shapes = AgenteShapes,
        content = content,
    )
}
