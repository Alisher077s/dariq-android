package kz.aiu.dariq.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF39D9A0), onPrimary = Color(0xFF003829),
    secondary = Color(0xFF8DD9BA), onSecondary = Color(0xFF003828),
    secondaryContainer = Color(0xFF204A3C), onSecondaryContainer = Color(0xFFAEF2D2),
    background = Color(0xFF15191E), surface = Color(0xFF15191E),
    surfaceVariant = Color(0xFF28332F), onSurface = Color(0xFFF0F5F2),
    onSurfaceVariant = Color(0xFFA9B7B0)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF087F5B), onPrimary = Color.White,
    secondary = Color(0xFF087F5B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3EEDF), onSecondaryContainer = Color(0xFF103E2C),
    background = Color(0xFFF6F8F7), surface = Color(0xFFF6F8F7),
    surfaceVariant = Color(0xFFE2EBE5), onSurface = Color(0xFF182820),
    onSurfaceVariant = Color(0xFF52635B)
)

@Composable
fun DariQTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography, content = content)
}
