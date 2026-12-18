package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HeaderIcon(profile: Boolean, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        val color = LocalContentColor.current
        Canvas(Modifier.size(24.dp)) {
            val unit = size.width / 24
            fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
            if (profile) {
                drawCircle(color, 4f * unit, point(12f, 7f), style = Stroke(1.8f * unit))
                drawArc(color, 190f, 160f, false, point(3f, 13f), Size(18f * unit, 15f * unit),
                    style = Stroke(1.8f * unit))
            } else {
                drawCircle(color, 6f * unit, point(12f, 12f), style = Stroke(1.8f * unit))
                drawCircle(color, 2f * unit, point(12f, 12f), style = Stroke(1.6f * unit))
                for (i in 0..7) {
                    val a = i * PI / 4
                    drawLine(color, point(12f + 7f * cos(a).toFloat(), 12f + 7f * sin(a).toFloat()),
                        point(12f + 10f * cos(a).toFloat(), 12f + 10f * sin(a).toFloat()), 1.8f * unit)
                }
            }
        }
    }
}
