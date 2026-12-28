package kz.aiu.dariq.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.design.HERO_GLOW_ALPHA
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private val themes = listOf(Triple("light", LightColors, LightExtendedColors), Triple("dark", DarkColors, DarkExtendedColors))

    private fun contrast(a: Color, b: Color): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + .05f) / (low + .05f)
    }

    private fun assertReadable(name: String, text: Color, background: Color, minimum: Float = 4.5f) {
        val actual = contrast(text, background)
        assertTrue("$name: $actual is below $minimum", actual >= minimum)
    }

    private fun textPairs(c: ColorScheme, x: DariqExtendedColors) = listOf(
        "background" to (c.onBackground to c.background), "surface" to (c.onSurface to c.surface),
        "muted on surface" to (c.onSurfaceVariant to c.surface), "muted on background" to (c.onSurfaceVariant to c.background),
        "muted on variant" to (c.onSurfaceVariant to c.surfaceVariant),
        "primary button" to (c.onPrimary to c.primary), "primary text" to (c.primary to c.surface),
        "secondary text" to (c.secondary to c.surface), "tertiary text" to (c.tertiary to c.surface),
        "error text" to (c.error to c.surface), "primary container" to (c.onPrimaryContainer to c.primaryContainer),
        "secondary container" to (c.onSecondaryContainer to c.secondaryContainer),
        "tertiary container" to (c.onTertiaryContainer to c.tertiaryContainer),
        "error container" to (c.onErrorContainer to c.errorContainer),
        "info text" to (x.info to c.surface), "info container" to (x.onInfoContainer to x.infoContainer),
    )

    @Test fun textIsReadableInBothThemes() {
        themes.forEach { (theme, c, x) ->
            textPairs(c, x).forEach { (name, pair) -> assertReadable("$theme $name", pair.first, pair.second) }
            assertReadable("$theme outline", c.outline, c.surface, 3f)
        }
    }

    @Test fun whiteTextIsReadableOnGradients() {
        themes.forEach { (theme, _, x) ->
            listOf(x.heroStart, x.heroMiddle, x.heroEnd).forEach { stop ->
                assertReadable("$theme hero", x.onHero, stop)
                assertReadable("$theme hero muted", x.onHeroMuted, stop)
            }
            // Glows at full strength over the gradient stops each one can cover.
            listOf(x.heroGlowTop to x.heroMiddle, x.heroGlowTop to x.heroEnd,
                x.heroGlowBottom to x.heroStart, x.heroGlowBottom to x.heroMiddle).forEach { (glow, stop) ->
                assertReadable("$theme hero under glow", x.onHero, glow.copy(alpha = HERO_GLOW_ALPHA).compositeOver(stop))
            }
            listOf(x.actionStart, x.actionEnd).forEach { assertReadable("$theme action button", Color.White, it) }
        }
    }

    @Test fun elevatedCardsStayWhiteInLightTheme() {
        assertEquals(LightColors.surface, LightColors.surfaceColorAtElevation(1.dp))
    }

    @Test fun logoTileKeepsItsColours() {
        assertEquals(Color(0xFF2455AC), DariqColors.Blue)
        assertEquals(Color(0xFF096B78), DariqColors.Ocean)
    }
}
