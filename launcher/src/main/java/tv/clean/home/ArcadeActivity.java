package tv.clean.home;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Modular Tahoe Arcade Gateway inside Tahoe TV.
 * Tahoe TV does NOT bundle Tahoe Arcade so the launcher stays slim.
 * - If standalone Tahoe Arcade Native App (`tech.kousozo.tahoe.arcade`) is installed: launches it directly.
 * - Otherwise: offers 1-click Native App download & install from `fk0u/tahoe-arcade` (Recommended)
 *   OR instant Web Client fallback (`https://fk0u.github.io/tahoe-arcade/`).
 */
public class ArcadeActivity extends Activity {
    public static final String ARCADE_PKG = "tech.kousozo.tahoe.arcade";
    public static final String ARCADE_WEB_URL = "https://fk0u.github.io/tahoe-arcade/";
    public static final String ARCADE_LATEST_API = "https://api.github.com/repos/fk0u/tahoe-arcade/releases/latest";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<TextView> buttons = new ArrayList<>();
    private int focusIdx = 0;
    private boolean busy = false;
    private boolean webOpen = false;

    private FrameLayout root, promptLayer;
    private WebView webView;
    private TextView statusText;
    private int dp1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp1 = Math.max(1, Math.round(getResources().getDisplayMetrics().density));

        // 1. If Tahoe Arcade Native App is already installed, launch it immediately!
        if (tryLaunchNativeArcade()) {
            finish();
            return;
        }

        // 2. Not installed yet: show clean Native Installer + Web Client fallback screen
        buildPromptUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!webOpen && tryLaunchNativeArcade()) {
            finish();
        }
    }

    private boolean tryLaunchNativeArcade() {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(ARCADE_PKG);
        if (launch == null) launch = pm.getLaunchIntentForPackage(ARCADE_PKG);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
                return true;
            } catch (Exception ignored) {}
        }
        return false;
    }

    private int dp(int v) { return v * dp1; }

    private void buildPromptUi() {
        root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1A102B, 0xFF0A0E1B, 0xFF05070D});
        root.setBackground(bg);

        promptLayer = new FrameLayout(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(42), dp(36), dp(42), dp(36));
        card.setBackground(pillBg(0xD8111728, 0x33FFFFFF, dp(24)));

        TextView badge = makeText("TAHOE ARCADE  ·  MODUL TERPISAH", 11, 0xFFA8FF1A, true);
        TextView title = makeText("Pasang Tahoe Arcade", 32, 0xFFFFFFFF, true);
        title.setPadding(0, dp(6), 0, dp(10));
        TextView desc = makeText(
                "Tahoe TV tidak menyertakan Tahoe Arcade secara bawaan agar ukuran tetap ringan. "
                        + "Disarankan memasang Native App dari repositori fk0u/tahoe-arcade untuk performa 60 FPS penuh, "
                        + "integrasi Play Games, dan Stik HP Tahoe Deck Pro.",
                14, 0xFFCBD5E1, false);
        desc.setPadding(0, 0, 0, dp(16));

        statusText = makeText("Status: Tahoe Arcade Native belum terpasang di TV ini.", 12, 0xFFFACC15, true);
        statusText.setPadding(0, 0, 0, dp(20));

        card.addView(badge);
        card.addView(title);
        card.addView(desc);
        card.addView(statusText);

        addBtn(card, "Download & Install Native App (Disarankan · 60 FPS)", this::downloadAndInstallNative);
        addBtn(card, "Buka Web Client (Tanpa Install · fk0u.github.io/tahoe-arcade)", this::openWebClient);
        addBtn(card, "Kembali ke Tahoe TV", this::finish);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(640), -2, Gravity.CENTER);
        promptLayer.addView(card, lp);
        root.addView(promptLayer, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        renderFocus();
    }

    private void addBtn(LinearLayout parent, String label, Runnable action) {
        final int idx = buttons.size();
        TextView tv = makeText(label, 14, 0xFFFFFFFF, true);
        tv.setPadding(dp(22), dp(14), dp(22), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> { focusIdx = idx; renderFocus(); action.run(); });
        parent.addView(tv);
        buttons.add(tv);
    }

    private void renderFocus() {
        for (int i = 0; i < buttons.size(); i++) {
            TextView b = buttons.get(i);
            boolean focused = (i == focusIdx);
            b.setTextColor(focused ? 0xFF090D16 : 0xFFF8FAFC);
            b.setBackground(pillBg(
                    focused ? 0xFFFFFFFF : (i == 0 ? 0x44FF4D00 : 0x1AFFFFFF),
                    focused ? 0xFFFFFFFF : (i == 0 ? 0xAAFF4D00 : 0x33FFFFFF),
                    dp(14)));
        }
    }

    private void downloadAndInstallNative() {
        if (busy) return;
        if (!About.ensureInstallPermission(this, statusText)) return;
        busy = true;
        statusText.setText("Mencari rilis terbaru fk0u/tahoe-arcade...");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(ARCADE_LATEST_API).openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "TahoeTV");
                c.setConnectTimeout(10_000); c.setReadTimeout(15_000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                    String line; while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject rel = new JSONObject(sb.toString());
                JSONArray assets = rel.optJSONArray("assets");
                String apkUrl = null;
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        if (a.optString("name").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url");
                            break;
                        }
                    }
                }
                if (apkUrl == null) throw new IllegalStateException("APK belum tersedia di rilis terbaru.");

                main.post(() -> statusText.setText("Mengunduh TahoeArcade-Android-TV.apk..."));
                HttpURLConnection dl = (HttpURLConnection) new URL(apkUrl).openConnection();
                dl.setInstanceFollowRedirects(true);
                dl.setRequestProperty("User-Agent", "TahoeTV");
                long total = dl.getContentLengthLong();
                File outFile = new File(getCacheDir(), "TahoeArcade-Android-TV.apk");
                try (InputStream in = dl.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[64 * 1024];
                    long got = 0; int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        final int pct = total > 0 ? (int) ((got * 100L) / total) : -1;
                        main.post(() -> statusText.setText(pct >= 0
                                ? ("Mengunduh Tahoe Arcade Native... " + pct + "%")
                                : "Mengunduh Tahoe Arcade Native..."));
                    }
                }
                main.post(() -> statusText.setText("Memasang Tahoe Arcade Native..."));
                installApkSession(outFile);
            } catch (Exception e) {
                main.post(() -> {
                    busy = false;
                    statusText.setText("Gagal mengunduh: " + e.getMessage() + " — coba Web Client.");
                });
            }
        }).start();
    }

    private void installApkSession(File apk) throws Exception {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ARCADE_PKG);
        if (Build.VERSION.SDK_INT >= 26) params.setInstallReason(PackageManager.INSTALL_REASON_USER);
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(params);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream o = s.openWrite("tahoe_arcade", 0, apk.length()); InputStream i = new FileInputStream(apk)) {
                byte[] b = new byte[64 * 1024]; int n;
                while ((n = i.read(b)) > 0) o.write(b, 0, n);
                s.fsync(o);
            }
            Intent doneIntent = new Intent(this, About.Done.class).setPackage(getPackageName());
            PendingIntent done = PendingIntent.getBroadcast(this, id, doneIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            s.commit(done.getIntentSender());
        }
        main.post(() -> {
            busy = false;
            statusText.setText("Konfirmasi pemasangan di layar TV, lalu Tahoe Arcade akan otomatis terbuka.");
        });
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void openWebClient() {
        webOpen = true;
        promptLayer.setVisibility(View.GONE);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#05070D"));
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebViewClient(new WebViewClient());
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        webView.loadUrl(ARCADE_WEB_URL);
        webView.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event);
        int kc = event.getKeyCode();
        if (webOpen && webView != null) {
            if (kc == KeyEvent.KEYCODE_BACK) {
                root.removeView(webView);
                webView.destroy(); webView = null; webOpen = false;
                promptLayer.setVisibility(View.VISIBLE);
                return true;
            }
            String k = kc == KeyEvent.KEYCODE_DPAD_LEFT ? "LEFT" : kc == KeyEvent.KEYCODE_DPAD_RIGHT ? "RIGHT"
                    : kc == KeyEvent.KEYCODE_DPAD_UP ? "UP" : kc == KeyEvent.KEYCODE_DPAD_DOWN ? "DOWN"
                    : (kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) ? "OK" : null;
            if (k != null) {
                webView.evaluateJavascript("window.__tvKey && window.__tvKey('" + k + "')", null);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (kc == KeyEvent.KEYCODE_BACK) { finish(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_UP) { focusIdx = Math.max(0, focusIdx - 1); renderFocus(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_DOWN) { focusIdx = Math.min(buttons.size() - 1, focusIdx + 1); renderFocus(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
            if (focusIdx == 0) downloadAndInstallNative();
            else if (focusIdx == 1) openWebClient();
            else finish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private TextView makeText(String txt, int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(txt); tv.setTextSize(sp); tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable pillBg(int fill, int stroke, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(radiusPx); d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    @Override
    protected void onDestroy() {
        if (webView != null) { webView.stopLoading(); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
