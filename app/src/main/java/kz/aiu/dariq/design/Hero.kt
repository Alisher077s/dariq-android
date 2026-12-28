package kz.aiu.dariq.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kz.aiu.dariq.ui.theme.DariqTheme

/** Strength of the glows. They sit off the corners, so text never meets their full strength. */
internal const val HERO_GLOW_ALPHA = .25f

/**
 * Background of the few large accent blocks: a teal-to-indigo gradient with two soft radial
 * glows. Not for ordinary cards, and never behind the logo.
 */
@Composable
fun Modifier.heroBackground(): Modifier {
    val colors = DariqTheme.colors
    val shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge
    return clip(shape).drawBehind {
        drawRect(Brush.linearGradient(listOf(colors.heroStart, colors.heroMiddle, colors.heroEnd)))
        fun glow(color: Color, center: Offset) {
            val radius = size.width * .5f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = HERO_GLOW_ALPHA), Color.Transparent), center, radius),
                radius, center)
        }
        glow(colors.heroGlowTop, Offset(size.width, -size.height * .15f))
        glow(colors.heroGlowBottom, Offset(0f, size.height * 1.35f))
    }
}
