package kz.aiu.dariq.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF80D9B7), onPrimary = Color(0xFF003829),
    secondary = Color(0xFFC9B6F0), onSecondary = Color(0xFF30214C),
    background = Color(0xFF17191F), surface = Color(0xFF20232B),
    surfaceVariant = Color(0xFF303440), onSurface = Color(0xFFE9E7EF),
    onSurfaceVariant = Color(0xFFC2C4D0)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF006A50), onPrimary = Color.White,
    secondary = Color(0xFF66518D), background = Color(0xFFF8F7FC),
    surface = Color(0xFFF8F7FC), surfaceVariant = Color(0xFFE7E3EF)
)

@Composable
fun DariQTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography, content = content)
}
