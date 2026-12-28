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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Brief, skippable branding after the system launch window, 600 ms in all. The app below is already
 * composed, so nothing waits for it. It is not shown when a reminder opened the app.
 */
@Composable
fun DariqLaunchOverlay(onFinished: () -> Unit) {
    val enabled = motionEnabled()
    val appear = remember { Animatable(0f) }
    val leave = remember { Animatable(1f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(enabled) {
        if (enabled) {
            appear.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            delay(120)
            leave.animateTo(0f, tween(180))
        }
        finish()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = leave.value }.background(LaunchBackground)
        .pointerInput(Unit) { detectTapGestures { finish() } }
        .semantics { contentDescription = "DariQ" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(360.dp).graphicsLayer { alpha = appear.value; scaleX = .5f + .5f * appear.value; scaleY = scaleX }) {
            drawCircle(Brush.radialGradient(0f to Color(0x992DD4BF), .4f to Color(0x554338CA), 1f to Color.Transparent))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.graphicsLayer { alpha = appear.value }) {
            DariqMark(Modifier.size(100.dp).graphicsLayer { scaleX = .9f + .1f * appear.value; scaleY = scaleX })
            Text("DariQ", color = Color.White, style = MaterialTheme.typography.headlineLarge)
        }
    }
}

private val LaunchBackground = Color(0xFF062A26)
