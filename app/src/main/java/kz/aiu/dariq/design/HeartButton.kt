package kz.aiu.dariq.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kz.aiu.dariq.R

/**
 * Favorite toggle. The heart squeezes and springs when [saved] turns true after a tap; a list that
 * merely scrolls into view does not move. The state is spoken, not only shown by fill and colour.
 */
@Composable
fun HeartButton(saved: Boolean, name: String, onToggle: () -> Unit, modifier: Modifier = Modifier,
    idleTint: Color = MaterialTheme.colorScheme.onSurfaceVariant, savedTint: Color = MaterialTheme.colorScheme.primary) {
    val scale = remember { Animatable(1f) }
    val motion = motionEnabled()
    var previous by remember { mutableStateOf(saved) }
    LaunchedEffect(saved) {
        if (saved && !previous && motion) scale.animateTo(1f, keyframes {
            durationMillis = 340
            .72f at 70
            1.38f at 190
            .92f at 270
        })
        previous = saved
    }
    val label = stringResource(R.string.fav_toggle, name)
    val state = stringResource(if (saved) R.string.fav_saved else R.string.fav_not_saved)
    IconButton(onClick = onToggle, modifier = modifier.semantics { contentDescription = label; stateDescription = state }) {
        DariqGlyph(if (saved) Glyph.HeartFilled else Glyph.Heart,
            Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
            tint = if (saved) savedTint else idleTint, size = androidx.compose.ui.unit.Dp(24f))
    }
}
