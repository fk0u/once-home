package tech.kousozo.tahoetv

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.kousozo.tahoetv.core.Brand

/** What the little TV at the top of the installer shows: the same thing the real TV is showing at that moment, so people
 *  know what to look for (the "Allow USB debugging?" question, the Build row to press seven times). */
enum class TvScene { Searching, Guide, Ask, Ready, Installing, Done, Stopped }

private val ScreenTop = Color(Brand.SURFACE_HI)

@Composable
fun TvArt(scene: TvScene, progress: Float = 0f, modifier: Modifier = Modifier, width: Dp = 260.dp) {
    val still = ThemePrefs.reduceMotion
    val beat = if (still) 0.5f else rememberInfiniteTransition(label = "tv").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "beat").value
    val done by animateFloatAsState(progress, tween(if (still) 0 else 350), label = "sent")
    Column(modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) { // the page text says the same in words
        Box(
            Modifier.width(width).aspectRatio(16f / 9f).clip(RoundedCornerShape(width * 0.045f)).background(Color(0xFF05070A))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(width * 0.045f)).padding(width * 0.02f)
                .clip(RoundedCornerShape(width * 0.03f)).background(Brush.verticalGradient(listOf(ScreenTop, Color(Brand.NIGHT)))),
            contentAlignment = Alignment.Center,
        ) {
            when (scene) {
                TvScene.Searching -> Canvas(Modifier.fillMaxSize()) {
                    repeat(3) { i ->
                        val p = (beat + i / 3f) % 1f
                        drawCircle(Color(Brand.CYAN).copy(alpha = (1 - p) * 0.55f), size.height * (0.1f + p * 0.75f), center, style = Stroke(2.dp.toPx()))
                    }
                    drawCircle(Color(Brand.CYAN), 5.dp.toPx(), center)
                }
                TvScene.Guide -> Row(Modifier.fillMaxSize().padding(width * 0.05f), horizontalArrangement = Arrangement.spacedBy(width * 0.05f)) {
                    Column(Modifier.weight(0.8f).fillMaxHeight(), verticalArrangement = Arrangement.Center) { Bar(0.9f, width, 0.9f); Spacer(Modifier.height(width * 0.03f)); Bar(0.6f, width, 0.35f) }
                    Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(width * 0.02f, Alignment.CenterVertically)) {
                        Bar(0.7f, width, 0.3f); Bar(0.8f, width, 0.3f)
                        val press = ((beat * 7).toInt() + 1).coerceAtMost(7)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = width * 0.03f, vertical = width * 0.018f), verticalAlignment = Alignment.CenterVertically) {
                            Text("Build", color = Color(Brand.INK), fontSize = (width.value * 0.045f).sp, lineHeight = (width.value * 0.05f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("$press/7", color = Color(Brand.LAKE), fontSize = (width.value * 0.045f).sp, lineHeight = (width.value * 0.05f).sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TvScene.Ask -> Column(
                    Modifier.fillMaxWidth(0.74f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF453830)).padding(width * 0.045f),
                    verticalArrangement = Arrangement.spacedBy(width * 0.028f),
                ) {
                    Text("USB debugging?", color = Color.White, fontSize = (width.value * 0.052f).sp, lineHeight = (width.value * 0.06f).sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(width * 0.025f)) {
                        Box(Modifier.size(width * 0.045f).clip(RoundedCornerShape(3.dp)).background(Color(Brand.CYAN)), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                                drawLine(Color(Brand.INK), Offset(0f, size.height * .55f), Offset(size.width * .4f, size.height * .9f), 1.5.dp.toPx())
                                drawLine(Color(Brand.INK), Offset(size.width * .4f, size.height * .9f), Offset(size.width, size.height * .1f), 1.5.dp.toPx())
                            }
                        }
                        Bar(0.7f, width, 0.4f)
                    }
                    val glow = if (still) 1f else 0.7f + 0.3f * kotlin.math.abs(1f - 2f * beat)
                    Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = glow)).padding(horizontal = width * 0.06f, vertical = width * 0.014f)) {
                        Text("OK", color = Color(Brand.INK), fontSize = (width.value * 0.045f).sp, lineHeight = (width.value * 0.05f).sp, fontWeight = FontWeight.Bold)
                    }
                }
                TvScene.Installing -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(width * 0.05f)) {
                    BrandMark(width * 0.2f, tint = Color.White)
                    ProgressBar(done, Modifier.width(width * 0.45f))
                }
                TvScene.Ready -> BrandMark(width * 0.24f, tint = Color.White)
                TvScene.Stopped -> Canvas(Modifier.size(width * 0.16f)) {
                    drawCircle(Color(Brand.LIVE), style = Stroke(3.dp.toPx()))
                    drawLine(Color.White, Offset(center.x, size.height * .28f), Offset(center.x, size.height * .56f), 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(Color.White, 2.dp.toPx(), Offset(center.x, size.height * .7f))
                }
                TvScene.Done -> Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(Brand.LAKE_DEEP), Color(Brand.LAKE), Color(Brand.CYAN)))).padding(width * 0.05f)) {
                    Bar(0.34f, width, 1f); Spacer(Modifier.height(width * 0.02f)); Bar(0.22f, width, 0.5f)
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(width * 0.03f)).background(Color.White.copy(alpha = 0.2f)).padding(width * 0.022f), horizontalArrangement = Arrangement.spacedBy(width * 0.022f)) {
                        listOf(0xFFE5484D, 0xFF30A46C, 0xFFF5A524, 0xFF3E63DD, 0xFFEDEEF0).forEach { Box(Modifier.weight(1f).aspectRatio(1.7f).clip(RoundedCornerShape(width * 0.018f)).background(Color(it))) }
                    }
                }
            }
        }
        Box(Modifier.width(width * 0.3f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
    }
}

@Composable
private fun Bar(fraction: Float, w: Dp, alpha: Float) =
    Box(Modifier.fillMaxWidth(fraction).height(w * 0.028f).clip(CircleShape).background(Color.White.copy(alpha = alpha)))
