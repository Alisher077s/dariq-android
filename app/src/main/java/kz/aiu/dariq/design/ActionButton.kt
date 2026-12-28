package kz.aiu.dariq.design

import androidx.compose.ui.graphics.Brush
import kz.aiu.dariq.ui.theme.DariqTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr

/**
 * Primary action (the design system's PrimaryActionButton): brand gradient, pressed scale,
 * disabled and loading states. While [loading] it ignores taps, so a second press cannot
 * send the same request twice.
 */
@Composable
fun DariqActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, loading: Boolean = false, loadingLabel: String? = null, glyph: Glyph? = null) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motion = motionEnabled()
    val scale by animateFloatAsState(if (pressed && motion) .97f else 1f, label = "button press")
    val busyText = loadingLabel ?: tr("Загрузка…")
    val active = enabled || loading
    val fill = if (active) Modifier.background(Brush.linearGradient(listOf(DariqTheme.colors.actionStart, DariqTheme.colors.actionEnd)))
        else Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(MaterialTheme.shapes.medium).then(fill)
        .clickable(interactionSource = interactions, indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled && !loading, role = Role.Button, onClick = onClick)
        .semantics { if (loading) stateDescription = busyText }
        .heightIn(min = 50.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        AnimatedContent(loading, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "button state") { busy ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val content = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else if (glyph != null) DariqGlyph(glyph, tint = content, size = 18.dp)
                Text(if (busy) busyText else label, fontWeight = FontWeight.SemiBold, color = content,
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Same name as in the design system docs; the implementation is [DariqActionButton]. */
@Composable
fun PrimaryActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, loading: Boolean = false, loadingLabel: String? = null, glyph: Glyph? = null) =
    DariqActionButton(label, onClick, modifier, enabled, loading, loadingLabel, glyph)

/** Secondary action with the same shape and height as the primary one. */
@Composable
fun SecondaryActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, glyph: Glyph? = null, destructive: Boolean = false) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (enabled) color.copy(alpha = .6f) else MaterialTheme.colorScheme.outline.copy(alpha = .4f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
        if (glyph != null) { DariqGlyph(glyph, size = 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
