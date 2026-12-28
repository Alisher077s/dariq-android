package kz.aiu.dariq.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R

/** A light band that crosses placeholders while something really is loading. Still when motion is reduced. */
@Composable
fun Modifier.shimmer(): Modifier {
    if (!motionEnabled()) return this
    val phase by rememberInfiniteTransition(label = "shimmer").animateFloat(-1f, 2f,
        infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "shimmer phase")
    val band = MaterialTheme.colorScheme.surface.copy(alpha = .65f)
    return drawWithContent {
        drawContent()
        val x = phase * size.width
        drawRect(Brush.linearGradient(listOf(Color.Transparent, band, Color.Transparent), Offset(x, 0f), Offset(x + size.width * .6f, 0f)))
    }
}

@Composable
private fun Bone(modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceVariant).shimmer())
}

/** Placeholder cards in the shape of the list they will become. TalkBack hears one "loading". */
@Composable
fun SkeletonList(modifier: Modifier = Modifier, count: Int = 3) {
    val description = stringResource(R.string.design_loading_described)
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = description; liveRegion = LiveRegionMode.Polite
    }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Bone(Modifier.size(68.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Bone(Modifier.fillMaxWidth(.8f).height(14.dp))
                        Bone(Modifier.fillMaxWidth(.55f).height(12.dp))
                        Bone(Modifier.fillMaxWidth(.65f).height(12.dp))
                    }
                }
            }
        }
    }
}
