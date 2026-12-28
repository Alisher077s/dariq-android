package kz.aiu.dariq.design

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import kz.aiu.dariq.ui.theme.DariqTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R

/** Tone of a state block: decides the icon well colour, never the only carrier of meaning. */
enum class StateTone { Neutral, Info, Warning, Error }

@Composable
private fun toneColors(tone: StateTone): Pair<Color, Color> {
    val extended = DariqTheme.colors
    return with(MaterialTheme.colorScheme) {
    when (tone) {
        StateTone.Neutral -> secondaryContainer to onSecondaryContainer
        StateTone.Info -> extended.infoContainer to extended.onInfoContainer
        StateTone.Warning -> tertiaryContainer to onTertiaryContainer
        StateTone.Error -> errorContainer to onErrorContainer
    }
    }
}

/**
 * Shared layout for empty, error and offline states: icon, title, message and at most one
 * primary and one secondary action, so every screen offers a useful next step.
 */
@Composable
fun StateBlock(
    glyph: Glyph, title: String, message: String?, modifier: Modifier = Modifier, tone: StateTone = StateTone.Neutral,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null, onSecondary: (() -> Unit)? = null, announce: Boolean = false,
) {
    val (well, onWell) = toneColors(tone)
    // The block settles into place once; with system animations off it is simply there.
    val motion = motionEnabled()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(if (shown || !motion) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "state block")
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = progress; scaleX = .94f + .06f * progress; scaleY = .94f + .06f * progress }
        .padding(vertical = 20.dp, horizontal = 8.dp)
        .then(if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(56.dp).background(well, CircleShape), contentAlignment = Alignment.Center) {
            DariqGlyph(glyph, tint = onWell, size = 26.dp)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        if (!message.isNullOrBlank()) Text(message, style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(2.dp))
            DariqActionButton(actionLabel, onAction, Modifier.widthIn(min = 180.dp))
        }
        if (secondaryLabel != null && onSecondary != null) SecondaryActionButton(secondaryLabel, onSecondary)
    }
}

/** Nothing to show yet, with the action that fills the screen. */
@Composable
fun EmptyState(title: String, message: String?, modifier: Modifier = Modifier, glyph: Glyph = Glyph.Info,
    actionLabel: String? = null, onAction: (() -> Unit)? = null) =
    StateBlock(glyph, title, message, modifier, StateTone.Neutral, actionLabel, onAction)

/** A failed request. Retry calls the same ViewModel action again. */
@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier,
    title: String = stringResource(R.string.design_error_title),
    secondaryLabel: String? = null, onSecondary: (() -> Unit)? = null) =
    StateBlock(Glyph.Alert, title, message, modifier, StateTone.Error,
        onRetry?.let { stringResource(R.string.design_retry) }, onRetry, secondaryLabel, onSecondary, announce = true)

/** A real request is running. Shown only while the ViewModel reports loading. */
@Composable
fun LoadingState(modifier: Modifier = Modifier, label: String = stringResource(R.string.design_loading)) {
    val description = stringResource(R.string.design_loading_described)
    Row(modifier.fillMaxWidth().padding(vertical = 24.dp).semantics(mergeDescendants = true) {
        contentDescription = description; liveRegion = LiveRegionMode.Polite
    }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Compact notice inside a screen, e.g. "showing cached data". Text always states the
 * meaning; the icon and colour only support it.
 */
@Composable
fun NoticeBanner(text: String, modifier: Modifier = Modifier, glyph: Glyph = Glyph.Info, tone: StateTone = StateTone.Info,
    actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val (container, content) = toneColors(tone)
    Surface(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, shape = MaterialTheme.shapes.medium,
        color = container, contentColor = content) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DariqGlyph(glyph, Modifier.clearAndSetSemantics { }, tint = content)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null && onAction != null) {
                androidx.compose.material3.TextButton(onClick = onAction,
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = content)) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Offline banner shared by screens that keep working with local data. */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) =
    NoticeBanner(stringResource(R.string.design_offline_title) + ". " + stringResource(R.string.design_offline_message),
        modifier, Glyph.CloudOff, StateTone.Warning, onRetry?.let { stringResource(R.string.design_retry) }, onRetry)
