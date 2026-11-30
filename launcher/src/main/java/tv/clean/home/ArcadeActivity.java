package tv.clean.home;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import tech.kousozo.tahoetv.core.ArcadeServer;

/**
 * Built-in WebView client for Tahoe Arcade on Android TV.
 * Hosts the local HTTP + SSE relay so phones on the same Wi-Fi connect via browser
 * as motion cameras or arcade joysticks while the TV displays the HTML5 game at 1080p.
 */
public class ArcadeActivity extends Activity {
    private WebView webView;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ArcadeBridge.attach(this);
        String url = ArcadeServer.ensureRunning(ArcadeServer.DEFAULT_PORT);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#080A12"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#080A12"));
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                if (request != null) request.grant(request.getResources());
            }
        });
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        webView.loadUrl(url);
        webView.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (webView != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            String key = null;
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT: key = "LEFT"; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: key = "RIGHT"; break;
                case KeyEvent.KEYCODE_DPAD_UP: key = "UP"; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: key = "DOWN"; break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A: key = "OK"; break;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                case KeyEvent.KEYCODE_BUTTON_B:
                    webView.evaluateJavascript("(window.__tvBack ? window.__tvBack() : 'exit')", res -> {
                        if (res == null || res.contains("exit")) finish();
                    });
                    return true;
                default: break;
            }
            if (key != null) {
                webView.evaluateJavascript("window.__tvKey && window.__tvKey('" + key + "')", null);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
