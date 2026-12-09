package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * ONCE+ room data: the TV token + room number (set by staff over adb, see RoomConfig) and the room's bundle from the
 * control plane (GET /api/hospitality/tv): branding, greeting, Channel 0, VOD, promos, facilities, menu, help.
 * The last bundle is cached so the screen works offline and paints instantly after a reboot.
 */
final class Hosp {
    interface Done { void ok(JSONObject o); }
    interface Fail { void err(String msg); }

    private Hosp() {}

    static SharedPreferences prefs(Context c) { return AppInstaller.prefs(c); }
    static String token(Context c) { return prefs(c).getString("token", ""); }
    static String room(Context c) { return prefs(c).getString("room", ""); }
    static boolean enrolled(Context c) { return !token(c).isEmpty() && !room(c).isEmpty(); }

    static String base(Context c) {
        String s = prefs(c).getString("server", "");
        // fail closed: a configured but invalid server must never send the hotel's token to another host
        if (!s.isEmpty() && !RoomConfig.validServer(s)) throw new IllegalStateException("server tidak valid: daftarkan ulang TV dengan https://");
        if (s.isEmpty()) s = tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl();
        return s.replaceAll("/+$", "");
    }

    /** Last bundle (or an empty object before the first fetch). */
    static JSONObject cached(Context c) {
        try { return new JSONObject(prefs(c).getString("bundle", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static int accent(JSONObject b) {
        try { return Color.parseColor(b.optJSONObject("branding").optString("accent", "#FF8A5C")); } catch (Exception e) { return 0xFFFF8A5C; }
    }

    static JSONArray list(JSONObject b, String key) {
        JSONArray a = b.optJSONArray(key);
        return a == null ? new JSONArray() : a;
    }

    static void refresh(android.app.Activity a, Done ok, Fail fail) {
        if (!enrolled(a)) { if (fail != null) fail.err("TV belum didaftarkan ke hotel"); return; }
        Net.bg.execute(() -> {
            try {
                JSONObject o = new JSONObject(http(a, "GET", "/api/hospitality/tv?room=" + enc(room(a)), null));
                prefs(a).edit().putString("bundle", o.toString()).apply();
                a.runOnUiThread(() -> ok.ok(o));
            } catch (Exception e) {
                if (fail != null) a.runOnUiThread(() -> fail.err(String.valueOf(e.getMessage())));
            }
        });
    }

    /** Sends an order or a help call; the hotel dashboard shows it within seconds. */
    static void post(android.app.Activity a, JSONObject body, Done ok, Fail fail) {
        Net.bg.execute(() -> {
            try {
                JSONObject o = new JSONObject(http(a, "POST", "/api/hospitality/tv/requests?room=" + enc(room(a)), body.toString()));
                a.runOnUiThread(() -> ok.ok(o));
            } catch (Exception e) {
                a.runOnUiThread(() -> fail.err(String.valueOf(e.getMessage())));
            }
        });
    }

    static void requests(android.app.Activity a, Done ok) {
        Net.bg.execute(() -> {
            try {
                JSONObject o = new JSONObject(http(a, "GET", "/api/hospitality/tv/requests?room=" + enc(room(a)), null));
                a.runOnUiThread(() -> ok.ok(o));
            } catch (Exception ignored) { /* status list just stays as it was */ }
        });
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String http(Context c, String method, String path, String body) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(base(c) + path).openConnection();
        try {
            h.setRequestMethod(method);
            h.setConnectTimeout(8000); h.setReadTimeout(10000);
            h.setRequestProperty("X-Hotel-Token", token(c));
            h.setRequestProperty("User-Agent", "ONCE+");
            if (body != null) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = h.getResponseCode();
            InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (in != null) try (InputStream i = in) { byte[] b = new byte[8192]; int n; while ((n = i.read(b)) > 0) out.write(b, 0, n); }
            String s = out.toString("UTF-8");
            if (code >= 400) {
                String msg = "HTTP " + code;
                try { msg = new JSONObject(s).optString("error", msg); } catch (Exception ignored) { /* keep HTTP code */ }
                throw new java.io.IOException(msg);
            }
            return s;
        } finally { h.disconnect(); }
    }

    /**
     * Instant updates: one background thread holds GET /api/hospitality/tv/events open (server-sent events). Each
     * "changed" or "request" event calls onChange on the main thread. Reconnects with backoff; costs one idle socket.
     */
    static final class Live implements Runnable {
        private final Context app;
        private final Runnable onChange;
        private volatile boolean running = true;
        private volatile HttpURLConnection conn;
        private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

        private Live(Context c, Runnable onChange) { this.app = c.getApplicationContext(); this.onChange = onChange; }

        static Live start(Context c, Runnable onChange) {
            Live l = new Live(c, onChange);
            Thread t = new Thread(l, "once-hosp-live");
            t.setDaemon(true);
            t.start();
            return l;
        }

        void stop() {
            running = false;
            HttpURLConnection h = conn;
            if (h != null) new Thread(h::disconnect).start(); // disconnect may block on some TVs: not on the UI thread
        }

        @Override public void run() {
            long backoff = 5000;
            boolean first = true;
            while (running) {
                if (enrolled(app)) {
                    try {
                        HttpURLConnection h = (HttpURLConnection) new URL(base(app) + "/api/hospitality/tv/events?room=" + enc(room(app))).openConnection();
                        conn = h;
                        h.setConnectTimeout(8000);
                        h.setReadTimeout(70_000); // server pings every 25 s
                        h.setRequestProperty("X-Hotel-Token", token(app));
                        h.setRequestProperty("Accept", "text/event-stream");
                        h.setRequestProperty("User-Agent", "ONCE+");
                        if (h.getResponseCode() == 200) {
                            backoff = 5000;
                            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8));
                            String line;
                            while (running && (line = r.readLine()) != null) {
                                if (!line.startsWith("event:")) continue;
                                String ev = line.substring(6).trim();
                                // "hello" after a reconnect: we may have missed changes while offline
                                if (ev.equals("changed") || ev.equals("request") || (ev.equals("hello") && !first)) ui.post(() -> { if (running) onChange.run(); });
                                if (ev.equals("hello")) first = false;
                            }
                        } else if (h.getResponseCode() == 401) backoff = 300_000; // revoked token: try rarely
                        h.disconnect();
                    } catch (Exception ignored) { /* offline: retry below */ }
                }
                if (!running) break;
                try { Thread.sleep(backoff); } catch (InterruptedException e) { break; }
                backoff = Math.min(backoff * 2, 60_000);
            }
        }
    }

    static String rupiah(long v) {
        return "Rp " + String.format(java.util.Locale.GERMANY, "%,d", v);
    }
}
