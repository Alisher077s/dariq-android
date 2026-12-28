package kz.aiu.dariq.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Roles that Material 3 does not have: blue for reference information, and the gradient and glows
 * of the few large accent blocks. Coral stays in `tertiary` and `error` for important statuses.
 */
@Immutable
data class DariqExtendedColors(
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val heroStart: Color,
    val heroMiddle: Color,
    val heroEnd: Color,
    val heroGlowTop: Color,
    val heroGlowBottom: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    /** Primary buttons; the same in both themes so white labels keep their contrast. */
    val actionStart: Color,
    val actionEnd: Color,
)

internal val LightExtendedColors = DariqExtendedColors(
    info = Color(0xFF2455AC), infoContainer = Color(0xFFE5EDFB), onInfoContainer = Color(0xFF153A7A),
    heroStart = Color(0xFF00796B), heroMiddle = Color(0xFF1B5FB8), heroEnd = Color(0xFF4338CA),
    heroGlowTop = Color(0xFF2DD4BF), heroGlowBottom = Color(0xFF818CF8),
    onHero = Color.White, onHeroMuted = Color(0xFFEAF6FF),
    actionStart = Color(0xFF00796B), actionEnd = Color(0xFF1B5FB8),
)

internal val DarkExtendedColors = LightExtendedColors.copy(
    info = Color(0xFF9DBBF5), infoContainer = Color(0xFF1B2D4F), onInfoContainer = Color(0xFFD9E5FF),
    heroStart = Color(0xFF0B5D52), heroMiddle = Color(0xFF14427F), heroEnd = Color(0xFF2E2774),
)

internal val LocalDariqColors = staticCompositionLocalOf { LightExtendedColors }

/** Corner radii: extraSmall 8, small 12 (tiles), medium 16 (controls), large 20 (cards), extraLarge 28 (hero). */
val DariqShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object DariqSpacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
}
