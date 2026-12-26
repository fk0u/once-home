package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings that can be changed at runtime (from the phone setup app over ADB, see Config) and fall back to
 *  config.xml / BuildConfig. Lets one public APK serve everyone: nothing personal or secret is compiled in. */
final class Cfg {
    static Context app;

    static SharedPreferences p(Context c) {
        if (app == null) app = c.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences("cfg", Context.MODE_PRIVATE);
        if (!styleChecked) { // a look that is locked for now falls back to tvOS, once per start
            styleChecked = true;
            String s = sp.getString("home_style", null);
            if (s != null && !styleOpen(s)) sp.edit().putString("home_style", "tvos").apply();
        }
        return sp;
    }
    private static boolean styleChecked;

    /** The looks that can be picked for now: tvOS, Material Flow, Klasik, Clean and Nothing. Ringkas and Mac show as "not available yet". */
    static boolean styleOpen(String id) { return "tvos".equals(id) || "material".equals(id) || "classic".equals(id) || "minimal".equals(id) || "nothing".equals(id); }

    /** Clean's background: the wallpaper alone (the default), or black with a glow in the focused app's colour. */
    static boolean cleanWall(Context c) { return "wall".equals(p(c).getString("clean_bg", "wall")); }

    /** Lite mode: one switch for slow devices. Forces the LIGHT tier, no motion, no focus glow/shine/shadow,
     *  no liquid glass (flat opaque panels), no live video preview on Home, no wallpaper rotation and no per-second clock.
     *  Always on for 512 MB-class boxes. */
    static boolean lite(Context c) { return lite(c, p(c).getString("home_style", "tvos")); }
    /** Lite as it would be with [style] saved (onboarding previews a look before saving it). */
    static boolean lite(Context c, String style) { return ("classic".equals(style) && !TvViewer.simpleMode(c)) || tiny(c) || p(c).getBoolean("lite_mode", liteDefault(c)); }

    /** Classic home style: the low-power look. Solid background (no photos in memory), no motion, no live previews. */
    static boolean plain(Context c) { return "classic".equals(p(c).getString("home_style", "tvos")) && !TvViewer.simpleMode(c); }

    private static Boolean tiny;
    /** 512 MB-class boxes (≤ 768 MB RAM): Lite mode is forced on, plus a smaller video buffer and image caches. */
    static boolean tiny(Context c) {
        if (tiny == null) {
            boolean t = false;
            android.app.ActivityManager am = (android.app.ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                t = mi.totalMem > 0 && mi.totalMem <= 768L * 1024 * 1024;
            }
            tiny = t || p(c).getBoolean("tiny_mode", false); // tiny_mode: force it (testing, or boxes that misreport RAM)
        }
        return tiny;
    }

    private static Boolean liteDefault;
    /** On by default on weak boxes (low-RAM flag or under ~1.6 GB), until the user switches it off. */
    private static boolean liteDefault(Context c) {
        if (liteDefault == null) {
            boolean low = false;
            android.app.ActivityManager am = (android.app.ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                low = am.isLowRamDevice() || (mi.totalMem > 0 && mi.totalMem < 1600L * 1024 * 1024);
            }
            liteDefault = low;
        }
        return liteDefault;
    }

    /** Text setting: phone-set value, else the resource default. */
    static String s(Context c, String key, int res) {
        String v = p(c).getString(key, null);
        return v == null || v.isEmpty() ? c.getString(res) : v;
    }

    /** API key / endpoint: phone-set value, else whatever was compiled in (secrets.properties, often empty). */
    static String key(String key, String compiled) {
        if (app == null) return compiled;
        String v = app.getSharedPreferences("cfg", Context.MODE_PRIVATE).getString(key, null);
        return v == null || v.isEmpty() ? compiled : v;
    }
}
