package kz.aiu.dariq.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kz.aiu.dariq.R
import kz.aiu.dariq.ui.theme.DariqColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val BrandGradient: Brush get() = Brush.linearGradient(listOf(DariqColors.Blue, DariqColors.Ocean))

@Composable
fun DariqMark(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(BrandGradient), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.dariq_mark), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun DariqBrand(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        DariqMark(Modifier.size(38.dp))
        Text("DariQ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Decorative illustration shared by the journal and launch screen. */
@Composable
fun MedicalIllustration(modifier: Modifier = Modifier) {
    val phaseState = ambientPhase()
    Canvas(modifier) {
        val phase = phaseState.value * (2 * PI).toFloat()
        withTransform({ scale(size.width / 120f, size.height / 120f, Offset.Zero) }) {
            val center = Offset(60f, 60f)
            drawCircle(Color.White.copy(alpha = .09f), 48f, center)
            drawCircle(Color.White.copy(alpha = .15f), 37f, center, style = Stroke(1f))
            rotate(-25f + 5f * sin(phase), center) {
                drawOval(Color.White.copy(alpha = .4f), Offset(7f, 43f), Size(106f, 34f), style = Stroke(1.3f))
                drawCircle(DariqColors.Mint, 3.2f, Offset(60f + 52f * cos(phase), 60f + 16f * sin(phase)))
            }
            rotate(35f + 4f * sin(phase), center) {
                drawRoundRect(Color(0x550B233C), Offset(46f, 35f), Size(30f, 57f),
                    androidx.compose.ui.geometry.CornerRadius(15f))
                drawRoundRect(Color(0xFFEAF5FF), Offset(43f, 31f), Size(30f, 57f),
                    androidx.compose.ui.geometry.CornerRadius(15f))
                drawRoundRect(DariqColors.Mint, Offset(43f, 31f), Size(30f, 30f),
                    androidx.compose.ui.geometry.CornerRadius(15f))
                drawRect(DariqColors.Mint, Offset(43f, 46f), Size(30f, 15f))
                drawLine(Color.White.copy(alpha = .8f), Offset(50f, 40f), Offset(50f, 50f), 2f)
            }
            drawCircle(DariqColors.Coral, 3f, Offset(94f, 24f + 3f * sin(phase)))
            drawCircle(DariqColors.Sky, 2f, Offset(23f, 88f))
        }
    }
}

/** Brief, skippable branding after the system launch window. */
@Composable
fun DariqLaunchOverlay(onFinished: () -> Unit) {
    val enabled = motionEnabled()
    val scale = remember { Animatable(.82f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(enabled) {
        if (enabled) {
            scale.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            delay(100)
        }
        finish()
    }
    Box(Modifier.fillMaxSize().background(BrandGradient)
        .pointerInput(Unit) { detectTapGestures { finish() } }
        .semantics { contentDescription = "DariQ" }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DariqMark(Modifier.size(100.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value })
            Text("DariQ", color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }
    }
}
