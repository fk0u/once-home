package tech.kousozo.tahoetv

import android.content.Context
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import tech.kousozo.tahoetv.core.OfficialPlayer

/** A channel in its broadcaster's own web player, adverts and all, as on the TV ([OfficialPlayer]). The page is kept while
 *  the picture moves between the small and the full-screen player, so it doesn't start over; off the screen it ends. */
private var web: WebView? = null
private var webUrl = ""
private var shown = 0 // stages holding the page: 0 for a second = it left the screen

private fun closeWeb() {
    val w = web ?: return
    web = null; webUrl = ""
    (w.parent as? ViewGroup)?.removeView(w)
    w.destroy()
}

@android.annotation.SuppressLint("SetJavaScriptEnabled")
private fun openWeb(c: Context, url: String): WebView {
    web?.let { if (webUrl == url) return it }
    closeWeb()
    val w = object : WebView(c) {
        override fun dispatchTouchEvent(e: MotionEvent) = false // taps and swipes are the app's: controls, next channel
    }
    w.setBackgroundColor(android.graphics.Color.BLACK)
    w.isFocusable = false
    w.settings.apply {
        javaScriptEnabled = true; domStorageEnabled = true; mediaPlaybackRequiresUserGesture = false
        useWideViewPort = true; loadWithOverviewMode = true; allowFileAccess = false; allowContentAccess = false
    }
    w.webViewClient = object : WebViewClient() {
        private var best = false
        private fun failed(v: WebView, why: String) { if (v === web) Playback.officialFailed(url, why) }
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.isForMainFrame // the player, never another page
        override fun onPageStarted(v: WebView, u: String?, icon: Bitmap?) { v.evaluateJavascript(OfficialPlayer.BEST_JS, null) }
        override fun onLoadResource(v: WebView, u: String) { if (!best && "detikVideo" in u) { best = true; v.evaluateJavascript(OfficialPlayer.BEST_JS, null) } } // the page is there, its player not yet
        override fun onPageFinished(v: WebView, u: String?) { v.evaluateJavascript(OfficialPlayer.FIT_JS, null) }
        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) failed(v, "galat ${e.errorCode}") }
        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.isForMainFrame) failed(v, "HTTP ${e.statusCode}") }
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
            val mine = v === web
            if (mine) { closeWeb(); Playback.officialFailed(url, "proses web berhenti") }
            return true
        }
    }
    w.webChromeClient = object : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) // not the grey play sign
    }
    web = w; webUrl = url
    w.loadUrl(url)
    return w
}

/** Right away, not with the next frame: there is none once the app has left the screen. */
fun officialPlay(play: Boolean) { web?.evaluateJavascript(if (play) OfficialPlayer.PLAY_JS else OfficialPlayer.PAUSE_JS, null) }

/** Lines of the channel itself; a short advert has its own. */
private const val HEIGHT_JS = "(function(){var a=document.getElementsByTagName('video'),h=0,i;for(i=0;i<a.length;i++)if(!a[i].paused&&/^blob:/.test(a[i].currentSrc))h=Math.max(h,a[i].videoHeight);return h})()"

@Composable
fun OfficialStage(url: String, modifier: Modifier) {
    AndroidView({ FrameLayout(it) }, modifier, update = { box ->
        val w = runCatching { openWeb(box.context, url) }.getOrNull()
        if (w == null) box.post { Playback.officialFailed(url, "tidak ada WebView") }
        else if (w.parent !== box) {
            (w.parent as? ViewGroup)?.removeView(w)
            box.removeAllViews()
            box.addView(w, FrameLayout.LayoutParams(-1, -1))
        }
    }, onRelease = { it.removeAllViews() })
    val paused = Playback.paused
    LaunchedEffect(url, paused) {
        while (!paused) { // is the picture moving?
            delay(2_000)
            val w = web?.takeIf { webUrl == url } ?: continue
            w.evaluateJavascript(OfficialPlayer.WATCH_JS) { t -> Playback.officialTick(url, t.orEmpty().trim('"').takeIf { it != "null" }.orEmpty()) }
            w.evaluateJavascript(HEIGHT_JS) { h -> h?.toIntOrNull()?.takeIf { it > 0 }?.let { Playback.officialHeight(url, it) } }
        }
    }
    DisposableEffect(url) {
        shown++
        Playback.officialSeen(true)
        onDispose {
            shown--
            if (Playback.official == null) closeWeb()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (shown == 0 && web != null) { closeWeb(); Playback.officialSeen(false) } // a web player never runs unseen
            }, 1_000)
        }
    }
}
