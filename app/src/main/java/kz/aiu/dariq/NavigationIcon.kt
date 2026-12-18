package kz.aiu.dariq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp

@Composable
fun NavigationIcon(index: Int, selected: Boolean = false) {
    val scale by animateFloatAsState(if (selected) 1.12f else 1f, label = "navigation icon")
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
        withTransform({ scale(size.width / 24f, size.height / 24f, Offset.Zero) }) {
            fun line(a: Float, b: Float, c: Float, d: Float) =
                drawLine(color, Offset(a, b), Offset(c, d), 1.8f, StrokeCap.Round)
            when (index) {
                0 -> {
                    val roof = Path().apply {
                        moveTo(3f, 11f); lineTo(12f, 3f); lineTo(21f, 11f)
                        moveTo(6f, 10f); lineTo(6f, 21f); lineTo(18f, 21f); lineTo(18f, 10f)
                    }
                    drawPath(roof, color, style = Stroke(1.8f))
                }
                1 -> {
                    drawCircle(color, 6.5f, Offset(10f, 10f), style = Stroke(1.8f))
                    line(15f, 15f, 21f, 21f)
                }
                2 -> {
                    val pill = Path().apply {
                        moveTo(5f, 14f); lineTo(14f, 5f)
                        cubicTo(19f, 1f, 24f, 7f, 19f, 12f)
                        lineTo(11f, 20f); cubicTo(6f, 24f, 1f, 18f, 5f, 14f); close()
                    }
                    drawPath(pill, color, style = Stroke(1.8f))
                    line(9f, 10f, 15f, 16f)
                }
                3 -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 16f), CornerRadius(3f), style = Stroke(1.8f))
                    line(3f, 10f, 21f, 10f); line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
                }
                else -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = Stroke(1.8f))
                    line(12f, 7f, 12f, 12f); line(12f, 12f, 16f, 15f)
                }
            }
        }
    }
}
