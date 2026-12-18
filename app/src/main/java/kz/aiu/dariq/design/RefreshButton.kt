package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr

@Composable
fun DariqRefreshButton(loading: Boolean, refresh: () -> Unit) {
    val phase = if (loading) ambientPhase() else null
    val color = MaterialTheme.colorScheme.primary
    TextButton(onClick = refresh, enabled = !loading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(18.dp)) {
                val u = size.width / 24
                rotate((phase?.value ?: 0f) * 360f * 10f) {
                    drawArc(color, 35f, 275f, false, Offset(3*u, 3*u), Size(18*u, 18*u), style = Stroke(2*u))
                    val arrow = Path().apply {
                        moveTo(14*u, 3*u); lineTo(21*u, 3*u); lineTo(21*u, 10*u)
                    }
                    drawPath(arrow, color, style = Stroke(2*u))
                }
            }
            Text(tr(if (loading) "Загрузка…" else "Обновить"))
        }
    }
}
