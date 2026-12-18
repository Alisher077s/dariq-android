package kz.aiu.dariq.journal

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun JournalArt(category: String, modifier: Modifier = Modifier) {
    val base = when (category) {
        "Безопасность" -> Color(0xFF16483D)
        "Препараты" -> Color(0xFF343C65)
        else -> Color(0xFF25515A)
    }
    val mid = when (category) {
        "Безопасность" -> Color(0xFF248866)
        "Препараты" -> Color(0xFF6878AB)
        else -> Color(0xFF398B89)
    }
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).semantics { contentDescription = "Иллюстрация: $category" }) {
        withTransform({ scale(size.width / 400f, size.height / 180f, Offset.Zero) }) {
            drawRect(base, size = Size(400f, 180f))
            for (r in 34..190 step 22) {
                drawCircle(mid.copy(alpha = .38f), r.toFloat(), Offset(300f, 92f), style = Stroke(1.2f))
            }
            if (category == "Безопасность" || category == "Препараты") {
                fun capsule(x: Float, y: Float, angle: Float, color: Color) {
                    rotate(angle, Offset(x, y)) {
                        drawRoundRect(Color.Black.copy(alpha = .18f), Offset(x - 21, y - 40), Size(48f, 96f),
                            androidx.compose.ui.geometry.CornerRadius(24f))
                        drawRoundRect(Color(0xFFD9E9E0), Offset(x - 24, y - 48), Size(48f, 96f),
                            androidx.compose.ui.geometry.CornerRadius(24f))
                        drawRoundRect(color, Offset(x - 24, y - 48), Size(48f, 53f),
                            androidx.compose.ui.geometry.CornerRadius(24f))
                        drawRect(color, Offset(x - 24, y - 20), Size(48f, 25f))
                        drawLine(Color.White.copy(alpha = .48f), Offset(x - 14, y - 29), Offset(x - 14, y - 8), 3f)
                    }
                }
                capsule(230f, 91f, 35f, mid)
                capsule(318f, 100f, -38f, Color(0xFF49C694))
                capsule(365f, 43f, 52f, mid)
            } else {
                for (i in 0..8) {
                    val x = 160f + i * 28f
                    val y = 90f + kotlin.math.sin(i * 1.3f) * 39f
                    drawCircle(Color.Black.copy(alpha = .16f), 17f, Offset(x + 3, y + 5))
                    drawCircle(mid, 16f, Offset(x, y))
                    drawCircle(Color(0xFF8DDAC7), 7f, Offset(x - 4, y - 5))
                }
            }
        }
    }
}
