package tech.kousozo.tahoetv

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ARCADE_PKG = "tech.kousozo.tahoe.arcade"

/**
 * ONCE Arcade "Coming Soon" screen for Phone / Tablet / Smartboard Companion App.
 * ONCE Arcade is developed separately at fk0u/tahoe-arcade.
 */
@Composable
fun ArcadeScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val previewIntent = remember(ctx) {
        ctx.packageManager.getLaunchIntentForPackage(ARCADE_PKG)
            ?: ctx.packageManager.getLeanbackLaunchIntentForPackage(ARCADE_PKG)
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF070A12)).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("ONCE Arcade", color = Color.White, fontWeight = FontWeight.Bold, fontSize = TypeScale.Headline)
                Text("Segera Hadir · fk0u/tahoe-arcade", color = Color(0xFFA8FF1A), fontSize = TypeScale.Label)
            }
        }

        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF121829),
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = Color(0xFFA8FF1A), modifier = Modifier.size(40.dp))
                    Text("SEGERA HADIR", color = Color(0xFFA8FF1A), fontSize = TypeScale.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("ONCE Arcade", color = Color.White, fontSize = TypeScale.Title, fontWeight = FontWeight.Bold)
                    Text(
                        "Pusat game interaktif ONCE sedang dikembangkan secara terpisah di repositori publik fk0u/tahoe-arcade agar hadir dengan kualitas konsol 60 FPS yang matang.",
                        color = Color(0xFFCBD5E1),
                        fontSize = TypeScale.Body,
                        lineHeight = 20.sp,
                    )
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF090D16)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Kembali ke ONCE", fontWeight = FontWeight.Bold)
                    }
                    if (previewIntent != null) {
                        OutlinedButton(
                            onClick = { ctx.startActivity(previewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Buka Preview Terpasang", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
