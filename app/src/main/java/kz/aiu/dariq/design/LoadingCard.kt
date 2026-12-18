package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr

/** Used while a feed has no cached rows to display. */
@Composable
fun LoadingCard() {
    val phase = ambientPhase()
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = .20f)
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Загрузка…"), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge)
            Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                val x = (phase.value * 3f - 1f) * size.width
                val brush = Brush.linearGradient(listOf(base, highlight, base),
                    Offset(x, 0f), Offset(x + size.width, 0f))
                drawRoundRect(brush, Offset.Zero, Size(size.width, size.height * .34f), CornerRadius(6.dp.toPx()))
                drawRoundRect(brush, Offset(0f, size.height * .65f), Size(size.width * .65f, size.height * .3f),
                    CornerRadius(6.dp.toPx()))
            }
        }
    }
}
