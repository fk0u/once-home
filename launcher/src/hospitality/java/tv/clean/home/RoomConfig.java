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
            if (v != null) e.putString(k, v.length() > 200 ? v.substring(0, 200) : v.trim());
        }
        e.apply();
    }
}
