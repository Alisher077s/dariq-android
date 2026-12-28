package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * DariQ's own neutral drawing for a medicine. OpenFDA gives no photo and no reliable dosage form,
 * so every medicine gets the same capsule; it never pretends to show the package.
 */
@Composable
fun MedicineArt(modifier: Modifier = Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val u = minOf(size.width, size.height) / 80f
        val cx = size.width / 2
        val cy = size.height / 2
        drawOval(Color.Black.copy(alpha = .18f), Offset(cx - 25 * u, cy + 22 * u), Size(50 * u, 9 * u))
        rotate(-38f) {
            val corner = CornerRadius(13 * u)
            drawRoundRect(Color.White, Offset(cx - 30 * u, cy - 13 * u), Size(60 * u, 26 * u), corner)
            drawRoundRect(Color(0xFFB8C4FF), Offset(cx, cy - 13 * u), Size(30 * u, 26 * u), corner)
            drawRect(Color(0xFFB8C4FF), Offset(cx, cy - 13 * u), Size(14 * u, 26 * u))
            drawRoundRect(Color(0xFFDCE9F5), Offset(cx - 23 * u, cy - 9 * u), Size(18 * u, 4 * u), CornerRadius(2 * u))
        }
    }
}
