package tech.kousozo.tahoetv

import android.annotation.SuppressLint
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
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
import tech.kousozo.tahoetv.core.ArcadeServer

/**
 * Built-in WebView Client for Tahoe Arcade (Interactive Web Games + Phone LAN Controller/Camera).
 * Runs embedded [ArcadeServer] locally so Smartboard, Tablet, and Phone display the game while
 * any phone on the same Wi-Fi connects via browser as a motion camera or arcade joystick.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArcadeScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val displayUrl = remember {
        ArcadeServer.hostOverride = wifiAddress(ctx)?.takeIf { it.isNotBlank() }
        ArcadeServer.ensureRunning()
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(Modifier.fillMaxSize().background(Color(0xFF080A12)).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("Tahoe Arcade", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "HP Controller: ${ArcadeServer.controllerUrl()}",
                    color = Color(0xFFFFCA3A),
                    fontSize = 12.sp,
                    fontFamily = Mono,
                )
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang", tint = Color.White)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp))) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    WebView(c).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#080A12"))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webViewClient = WebViewClient()
                        webChromeClient = object : WebChromeClient() {
                            override fun onPermissionRequest(request: PermissionRequest?) {
                                request?.grant(request.resources)
                            }
                        }
                        loadUrl(displayUrl)
                        webViewRef = this
                    }
                },
                onRelease = { wv ->
                    wv.stopLoading()
                    wv.destroy()
                },
            )
        }
    }
}
