package tech.kousozo.tahoetv.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** The ensō splash, same beats as webOS (docs/brand/once/motion.html#splash): brush stroke 900 ms,
 *  ember pops in at 700 ms, letters rise at 850 ms, then the whole card fades away. */
@Composable
fun OnceSplash(onDone: () -> Unit) {
    val still = ThemePrefs.reduceMotion
    val brush = remember { Animatable(if (still) 1f else 0f) }
    val ember = remember { Animatable(if (still) 1f else 0f) }
    val word = remember { Animatable(if (still) 1f else 0f) }
    val out = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (!still) {
            launch { brush.animateTo(1f, tween(900, easing = CubicBezierEasing(.2f, .7f, .2f, 1f))) }
            launch { ember.animateTo(1f, tween(450, delayMillis = 700, easing = CubicBezierEasing(.3f, 1.6f, .5f, 1f))) }
            launch { word.animateTo(1f, tween(450, delayMillis = 850)) }
        }
        // timed on the frame clock (delayMillis), not wall-clock delay(), so offscreen snapshots step through it too
        out.animateTo(0f, tween(if (still) 0 else 400, delayMillis = if (still) 600 else 1700)) // reduced motion: hold, then snap away
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } } // modal while it shows
            .alpha(out.value)
            .graphicsLayer { val s = 1f + (1f - out.value) * 0.06f; scaleX = s; scaleY = s }
            .background(Brush.linearGradient(0f to Color(0xFF2A211C), 0.65f to Color(0xFF15100D))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(150.dp)) {
                val k = size.minDimension / 256f // the webOS SVG's 256-unit box
                val r = 88f * k
                // SVG arc from (205.7, 86.7) clockwise to (155.2, 44.3) around (128, 128): starts at -28°, sweeps 316°
                drawArc(
                    color = Color(0xFFFFB066), startAngle = -28f, sweepAngle = 316f * brush.value, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(128f * k - r, 128f * k - r),
                    size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
                    style = Stroke(width = 24f * k, cap = StrokeCap.Round),
                )
                drawCircle(Color(0xFFF07A45), radius = 26f * k * ember.value, center = androidx.compose.ui.geometry.Offset(124f * k, 140f * k))
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "ONCE", fontFamily = Quicksand, fontWeight = FontWeight.Bold, fontSize = 48.sp, letterSpacing = 13.sp,
                color = Color(0xFFFFF6EC),
                modifier = Modifier.alpha(word.value).graphicsLayer { translationY = (1f - word.value) * 18f },
            )
        }
    }
}
