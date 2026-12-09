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

    static String rupiah(long v) {
        return "Rp " + String.format(java.util.Locale.GERMANY, "%,d", v);
    }
}
