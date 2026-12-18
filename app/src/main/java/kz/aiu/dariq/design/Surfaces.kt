package kz.aiu.dariq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.tr
import kz.aiu.dariq.ui.theme.DariqColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun JournalHero() {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(BrandGradient)
        .padding(start = 18.dp, end = 8.dp, top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(tr("Медицинский журнал"), color = Color.White,
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tr("Новости и материалы из официальных источников"), color = Color(0xFFE4F2FF),
                style = MaterialTheme.typography.bodyMedium)
        }
        MedicalIllustration(Modifier.size(112.dp))
    }
}

/** A quiet decorative footer shared by all destinations. */
@Composable
fun DariqFooter(modifier: Modifier = Modifier) {
    val phase = ambientPhase()
    val background = MaterialTheme.colorScheme.surface
    Canvas(modifier.fillMaxWidth().height(26.dp).background(background)) {
        val w = size.width
        val h = size.height
        val shift = phase.value * 2 * PI
        val brush = Brush.horizontalGradient(listOf(DariqColors.Blue, DariqColors.Ocean, DariqColors.Coral))
        for (line in 0..2) {
            val path = Path()
            for (i in 0..64) {
                val x = w * i / 64f
                val y = (h * (.34 + line * .20) +
                    h * .12 * sin(i / 64.0 * 2 * PI + shift + line * .6)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, brush, style = Stroke(width = if (line == 1) 1.7f else 1f),
                alpha = if (line == 1) .65f else .32f)
        }
        drawCircle(DariqColors.Coral.copy(alpha = .8f), 2.5f, Offset(w * .82f, h * .4f))
    }
}
