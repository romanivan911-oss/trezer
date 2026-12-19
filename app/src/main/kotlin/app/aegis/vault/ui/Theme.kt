package app.aegis.vault.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.aegis.vault.TrezerColors

val TrezerButton = TrezerColors.TrezerButton
val OnButton = TrezerColors.OnButton

val TrezerDarkColorScheme = darkColorScheme(
    primary = TrezerColors.TrezerButton,
    onPrimary = TrezerColors.OnButton,
    primaryContainer = TrezerColors.NeonLilacDim,
    onPrimaryContainer = TrezerColors.NeonLilac,
    secondary = TrezerColors.NeonLilac,
    onSecondary = TrezerColors.BackgroundDeep,
    secondaryContainer = TrezerColors.SurfaceCard,
    onSecondaryContainer = TrezerColors.TextPrimary,
    tertiary = TrezerColors.TextCaption,
    onTertiary = TrezerColors.BackgroundDeep,
    tertiaryContainer = TrezerColors.SurfaceCard,
    onTertiaryContainer = TrezerColors.TextPrimary,
    background = TrezerColors.Background,
    onBackground = TrezerColors.TextPrimary,
    surface = TrezerColors.SurfaceCard,
    onSurface = TrezerColors.TextPrimary,
    surfaceVariant = TrezerColors.ProgressTrack,
    onSurfaceVariant = TrezerColors.TextCaption,
    error = TrezerColors.ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFF3A1620),
    onErrorContainer = TrezerColors.ErrorRed,
    outline = TrezerColors.NeonLilac,
    outlineVariant = TrezerColors.SurfaceBorder
)

@Composable
fun TrezerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TrezerDarkColorScheme, content = content)
}
