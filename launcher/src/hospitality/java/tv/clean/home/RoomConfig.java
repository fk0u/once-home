package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Staff setup over adb (only WRITE_SECURE_SETTINGS holders can send):
 * adb shell am broadcast -n tech.kousozo.once.hospitality/tv.clean.home.RoomConfig --es token ht_… --es room 101
 * Optional: --es server https://once.kousozo.tech (own control plane). Hotel name, Wi-Fi and greeting come from the
 * hotel dashboard; "hotel", "wifi" and "welcome" still work as offline fallbacks.
 */
public class RoomConfig extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        android.content.SharedPreferences.Editor e = AppInstaller.prefs(c).edit();
        if (i.getStringExtra("token") != null || i.getStringExtra("room") != null) e.remove("bundle"); // another hotel or room: drop the old bundle
        for (String k : new String[]{"token", "room", "server", "hotel", "wifi", "welcome"}) {
            String v = i.getStringExtra(k);
            if (v == null) continue;
            v = (v.length() > 200 ? v.substring(0, 200) : v).trim();
            // the TV token and guest orders travel to this server: never in cleartext
            if (k.equals("server") && !v.isEmpty() && !validServer(v)) {
                android.util.Log.w("ONCE+", "RoomConfig: server must be https://, ignored");
                continue;
            }
            e.putString(k, v);
        }
        e.apply();
    }

    /** https://host[:port][/path] (http only in debug builds), with a real host. */
    static boolean validServer(String v) {
        try {
            if (v.indexOf('?') >= 0 || v.indexOf('#') >= 0) return false; // API paths are appended to it
            java.net.URI u = new java.net.URI(v);
            boolean scheme = "https".equals(u.getScheme()) || (BuildConfig.DEBUG && "http".equals(u.getScheme()));
            return scheme && u.getHost() != null && !u.getHost().isEmpty() && u.getQuery() == null && u.getUserInfo() == null;
        } catch (Exception e) { return false; }
    }
}
