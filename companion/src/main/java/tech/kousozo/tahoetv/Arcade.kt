package tech.kousozo.tahoetv

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private const val ARCADE_PKG = "tech.kousozo.tahoe.arcade"
private const val ARCADE_WEB_URL = "https://fk0u.github.io/tahoe-arcade/"
private const val ARCADE_RELEASE_URL = "https://github.com/fk0u/tahoe-arcade/releases/latest"

/**
 * Modular Tahoe Arcade screen for Phone / Tablet / Smartboard Companion App.
 * Launches the standalone Native Tahoe Arcade App if installed, or offers Native APK download
 * (Recommended) and Web Client fallback.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArcadeScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val nativeIntent = remember(ctx) {
        ctx.packageManager.getLaunchIntentForPackage(ARCADE_PKG)
            ?: ctx.packageManager.getLeanbackLaunchIntentForPackage(ARCADE_PKG)
    }
    var showWebClient by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Color(0xFF070A12)).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = { if (showWebClient) showWebClient = false else onClose() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("Tahoe Arcade", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    if (showWebClient) "Web Client · fk0u.github.io/tahoe-arcade" else "Modul Terpisah · fk0u/tahoe-arcade",
                    color = Color(0xFFA8FF1A),
                    fontSize = 12.sp,
                )
            }
        }

        if (showWebClient) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(18.dp))) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c ->
                        WebView(c).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#05070D"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewClient = WebViewClient()
                            loadUrl(ARCADE_WEB_URL)
                        }
                    },
                )
            }
        } else {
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
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = Color(0xFFFF4D00), modifier = Modifier.size(40.dp))
                        Text("Tahoe Arcade", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Tahoe Arcade dipisahkan dari Tahoe TV agar lebih ringan. Disarankan memakai Aplikasi Native untuk performa 60 FPS penuh dan integrasi stik HP Tahoe Deck Pro.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        if (nativeIntent != null) {
                            Button(
                                onClick = { ctx.startActivity(nativeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D00)),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.SportsEsports, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Buka Tahoe Arcade Native", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ARCADE_RELEASE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D00)),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Download Native App (Disarankan)", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = { showWebClient = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Web Client (Tanpa Install)", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
