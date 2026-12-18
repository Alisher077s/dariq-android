package kz.aiu.dariq.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9BBCFF), onPrimary = Color(0xFF09275B),
    primaryContainer = Color(0xFF23447A), onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = DariqColors.Mint, onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF164C49), onSecondaryContainer = Color(0xFFB5F1E2),
    tertiary = Color(0xFFFFADA4), onTertiary = Color(0xFF542018),
    tertiaryContainer = Color(0xFF66332E), onTertiaryContainer = Color(0xFFFFDAD5),
    background = DariqColors.Night, surface = DariqColors.NightSurface,
    surfaceVariant = Color(0xFF263650), onSurface = Color(0xFFEBF1FF),
    onSurfaceVariant = Color(0xFFBBC9DF), outline = Color(0xFF8092AC)
)
private val LightColors = lightColorScheme(
    primary = DariqColors.Blue, onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF123368),
    secondary = DariqColors.Ocean, onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F0E8), onSecondaryContainer = Color(0xFF003D37),
    tertiary = Color(0xFFA73D32), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD5), onTertiaryContainer = Color(0xFF592019),
    background = DariqColors.Page, surface = Color.White,
    surfaceVariant = Color(0xFFE1EAF6), onSurface = DariqColors.Ink,
    onSurfaceVariant = Color(0xFF465B73), outline = Color(0xFF71839A)
)

@Composable
fun DariQTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography, content = content)
}
