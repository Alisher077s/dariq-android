package kz.aiu.dariq.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF55DCC4), onPrimary = Color(0xFF032B25),
    primaryContainer = Color(0xFF154A41), onPrimaryContainer = Color(0xFFB9F3E6),
    secondary = Color(0xFF7FE0CC), onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF17463E), onSecondaryContainer = Color(0xFFC3F2E7),
    tertiary = Color(0xFFFFB59B), onTertiary = Color(0xFF55200D),
    tertiaryContainer = Color(0xFF5C2C1B), onTertiaryContainer = Color(0xFFFFDBCF),
    error = Color(0xFFFF9F92), onError = Color(0xFF5C140E),
    errorContainer = Color(0xFF43201C), onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF071311), onBackground = Color(0xFFE8F4F1),
    surface = Color(0xFF10201D), onSurface = Color(0xFFE8F4F1),
    surfaceVariant = Color(0xFF16302B), onSurfaceVariant = Color(0xFF9DB7B1),
    outline = Color(0xFF6E8C85), outlineVariant = Color(0xFF243E39),
    surfaceDim = Color(0xFF071311), surfaceBright = Color(0xFF29433D),
    surfaceContainerLowest = Color(0xFF040D0B), surfaceContainerLow = Color(0xFF0C1A17),
    surfaceContainer = Color(0xFF10201D), surfaceContainerHigh = Color(0xFF172B27),
    surfaceContainerHighest = Color(0xFF1F3631),
    inverseSurface = Color(0xFFE8F4F1), inverseOnSurface = Color(0xFF0C2420), inversePrimary = Color(0xFF00695C),
)
internal val LightColors = lightColorScheme(
    primary = Color(0xFF00695C), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE7), onPrimaryContainer = Color(0xFF00382F),
    secondary = Color(0xFF00796B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEFE7), onSecondaryContainer = Color(0xFF00382F),
    tertiary = Color(0xFF9C4A2C), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4DA), onTertiaryContainer = Color(0xFF5C2410),
    error = Color(0xFFB03A31), onError = Color.White,
    errorContainer = Color(0xFFFDEAE7), onErrorContainer = Color(0xFF6E1D17),
    background = Color(0xFFF3F8F7), onBackground = Color(0xFF0C2420),
    surface = Color.White, onSurface = Color(0xFF0C2420),
    // Elevated cards stay white; a teal tint would make them vanish into the page.
    surfaceTint = Color.White,
    surfaceVariant = Color(0xFFE8F3F1), onSurfaceVariant = Color(0xFF4C625D),
    outline = Color(0xFF6F8782), outlineVariant = Color(0xFFDDEAE7),
    surfaceDim = Color(0xFFD7E5E2), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7FBFA),
    surfaceContainer = Color(0xFFEFF6F4), surfaceContainerHigh = Color(0xFFE8F3F1),
    surfaceContainerHighest = Color(0xFFE0EEEB),
    inverseSurface = Color(0xFF0C2420), inverseOnSurface = Color(0xFFE8F4F1), inversePrimary = Color(0xFF55DCC4),
)

/** Access to the roles Material 3 lacks, next to [MaterialTheme]. */
object DariqTheme {
    val colors: DariqExtendedColors
        @Composable get() = LocalDariqColors.current
}

@Composable
fun DariQTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDariqColors provides if (darkTheme) DarkExtendedColors else LightExtendedColors) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography, shapes = DariqShapes, content = content)
    }
}
