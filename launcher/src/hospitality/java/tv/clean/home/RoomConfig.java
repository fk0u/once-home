package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Staff setup over adb (only WRITE_SECURE_SETTINGS holders can send):
 * adb shell am broadcast -n tech.kousozo.once.hospitality/tv.clean.home.RoomConfig --es room 101 --es hotel "Hotel Kenanga" --es wifi "Kenanga-Guest / tamu2026"
 */
public class RoomConfig extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        android.content.SharedPreferences.Editor e = AppInstaller.prefs(c).edit();
        for (String k : new String[]{"room", "hotel", "wifi", "welcome"}) {
            String v = i.getStringExtra(k);
            if (v != null) e.putString(k, v.length() > 80 ? v.substring(0, 80) : v);
        }
        e.apply();
    }
}
