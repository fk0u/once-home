package tv.clean.home;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import java.util.*;

/** App scanning, dock persistence, Kids app tracking, and recent-app inspection extracted from [Home]. */
final class HomeDock {
    private HomeDock() {}

    static final Set<String> GAME_APPS = new HashSet<>(Arrays.asList(
            "com.limelight", "com.valvesoftware.steamlink", "com.playstation.remoteplay", "com.nvidia.geforcenow",
            "io.github.streetpea.chiaking", "com.metallic.chiaki", "com.gamepass", "com.microsoft.xcloud"));

    /** The TV's own ports among the apps (#323): "input:" and the input's id. */
    static final String PORT = "input:";
    static boolean cast(Home.App a) { return CastStage.PKG.equals(a.pkg); }

    static String dockKey(Home h) { return h.guest() ? "dock_guest" : "dock"; }

    static int dockSlotCap(Home h) {
        if (Home.minimal(h)) return CleanHome.MAX; // Clean's dock; the App library has every app
        int max = screenMax(h);
        return Math.max(3, Math.min(max, h.prefs.getInt("dock_slots", Math.min(h.dockSize, max))));
    }

    /** The most apps the dock holds on this screen: 6 on a 1080p stick (960 dp wide), more on wider TVs. */
    static int screenMax(android.content.Context c) {
        float wdp = c.getResources().getConfiguration().screenWidthDp;
        if (wdp <= 0) wdp = c.getResources().getDisplayMetrics().widthPixels / c.getResources().getDisplayMetrics().density;
        return wdp < 1100 ? 6 : wdp < 1500 ? 8 : 10;
    }

    private static final AppInstaller.App[] MODULES = {AppInstaller.ONMUSIC, AppInstaller.KARKADE};

    /** Which built-in modules were taken off this dock (a comma-separated list of their ids). */
    private static String offKey(Home h) { return dockKey(h) + "_off"; }

    /** The dock's apps in order. Music and Karkade are on it until someone takes them off, installed or not. */
    static List<String> dockPackages(Home h) {
        if (h.kids()) return new ArrayList<>(Kids.apps(h));
        List<String> l = savedPackages(h);
        List<String> off = Arrays.asList(h.prefs.getString(offKey(h), "").split(","));
        for (AppInstaller.App m : MODULES) {
            String now = m.installedPkg(h); if (now == null) now = m.pkgs[0];
            int at = -1;
            for (String p : m.pkgs) { int i = l.indexOf(p); if (i >= 0 && (at < 0 || i < at)) at = i; }
            if (at >= 0) { l.set(at, now); for (int i = l.size() - 1; i > at; i--) if (Arrays.asList(m.pkgs).contains(l.get(i))) l.remove(i); } // one tile, under the id it has now
            else if (!off.contains(m.id)) l.add(now);
        }
        return l;
    }

    /** Puts the apps that do not fit on the dock (loadApps drops the last regular ones) at the end of [pkgs]; returns how many do fit. */
    static int fit(Home h, List<String> pkgs) {
        int cap = dockSlotCap(h), over = pkgs.size() - cap;
        List<String> hidden = new ArrayList<>();
        for (int i = pkgs.size() - 1; hidden.size() < over && i >= 0; i--) {
            String p = pkgs.get(i); boolean keep = LiveTv.PKG.equals(p);
            for (AppInstaller.App m : MODULES) keep |= Arrays.asList(m.pkgs).contains(p);
            if (!keep) hidden.add(0, pkgs.remove(i));
        }
        pkgs.addAll(hidden);
        return Math.min(cap, pkgs.size());
    }

    private static List<String> savedPackages(Home h) {
        String saved = h.prefs.getString(dockKey(h), null);
        List<String> defaults = new ArrayList<>(Arrays.asList(h.getResources().getStringArray(R.array.dock_apps)));
        defaults.add(0, LiveTv.PKG); defaults.add(1, CastStage.PKG);
        if (saved == null) return defaults;
        List<String> l = saved.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(saved.split(",")));
        if (!h.guest() && !h.prefs.getBoolean("dock_v2", false)) {
            for (String p : defaults) if (!l.contains(p)) l.add(p);
            h.prefs.edit().putBoolean("dock_v2", true).putString("dock", TextUtils.join(",", l)).apply();
        }
        if (!h.guest() && !h.prefs.getBoolean("dock_live", false)) {
            l.remove(LiveTv.PKG); l.add(0, LiveTv.PKG);
            h.prefs.edit().putBoolean("dock_live", true).putString("dock", TextUtils.join(",", l)).apply();
        }
        if (!h.guest() && !h.prefs.getBoolean("dock_cast", false)) { // new in 4.1: once, at the end, after everything the owner put there
            if (!l.contains(CastStage.PKG)) l.add(CastStage.PKG);
            h.prefs.edit().putBoolean("dock_cast", true).putString("dock", TextUtils.join(",", l)).apply();
        }
        return l;
    }

    static void saveDock(Home h, List<String> pkgs) {
        android.content.SharedPreferences.Editor ed = h.prefs.edit().putString(dockKey(h), TextUtils.join(",", pkgs)).putBoolean("dock_v2", true);
        List<String> off = new ArrayList<>();
        for (AppInstaller.App m : MODULES) if (Collections.disjoint(Arrays.asList(m.pkgs), pkgs)) off.add(m.id); // left out on purpose: it stays off
        ed.putString(offKey(h), TextUtils.join(",", off));
        if (!h.guest()) ed.putBoolean("dock_live", true).putBoolean("dock_cast", true); // the owner's order: no migration may move ONCE Live back (a guest dock is separate)
        ed.apply();
        loadApps(h);
    }

    /** Mac look: replace the app's banner with its icon, drawn as a macOS app icon. */
    static void iconize(Home h, PackageManager pm, Home.App a, float radius) {
        a.banner = Tile.macIcon(h, rawIcon(h, pm, a), radius); a.icon = true; a.color = Ui.average(a.banner);
    }

    /** The app's icon as this TV shows it: the pack's while the app wears it, else its own. */
    static Drawable rawIcon(Home h, PackageManager pm, Home.App a) {
        Drawable own = ownIcon(h, pm, a); String style = Pack.style(h, a.pkg);
        if (style == null && own == null && !a.port) style = "color"; // no icon at all: the pack may know it
        Drawable d = style == null ? null : Pack.icon(h, a, own, style);
        return d == null ? own : d;
    }

    /** The app's own launcher icon (ONCE's for ONCE Live, a glyph for a built-in module not installed yet). */
    static Drawable ownIcon(Home h, PackageManager pm, Home.App a) {
        try {
            if (LiveTv.PKG.equals(a.pkg)) return h.getApplicationInfo().loadIcon(pm);
            if (a.module != null) return Identity.icon(h, a.module == AppInstaller.KARKADE);
            if (cast(a)) return Identity.castIcon(h);
            if (a.port) return Identity.portIcon(h);
            return pm.getApplicationIcon(a.pkg);
        } catch (Exception ignored) { return null; }
    }

    static void loadApps(Home h) {
        final String keep = h.focusedApp() == null ? null : h.focusedApp().pkg;
        final boolean cls = Cfg.plain(h); // Classic 2013: apps without a banner get a vivid glossy tile
        Net.local.execute(() -> {
            if (h.isDestroyed()) return;
            PackageManager pm = h.getPackageManager();
            Map<String, Home.App> found = new LinkedHashMap<>();
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                    ActivityInfo ai = ri.activityInfo;
                    if (ai.packageName.equals(h.getPackageName()) || found.containsKey(ai.packageName)) continue;
                    Home.App a = new Home.App();
                    a.pkg = ai.packageName; a.label = String.valueOf(ri.loadLabel(pm));
                    a.system = (ai.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
                    a.game = GAME_APPS.contains(a.pkg) || a.label.toLowerCase(Locale.ROOT).contains("chiaki")
                            || (android.os.Build.VERSION.SDK_INT >= 26 && ai.applicationInfo.category == android.content.pm.ApplicationInfo.CATEGORY_GAME);
                    a.launch = new Intent(Intent.ACTION_MAIN).addCategory(cat).setClassName(ai.packageName, ai.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    Drawable bn = ai.loadBanner(pm);
                    a.banner = bn != null ? bn : cls ? Tile.classicBanner(h, ri.loadIcon(pm)) : Tile.iconBanner(h, ri.loadIcon(pm), a.label);
                    a.own = a.real = bn; // only an actual TV banner (Material Flow shows it as is)
                    a.color = Ui.average(a.banner);
                    found.put(a.pkg, a);
                }
            }
            Home.App live = new Home.App();
            live.pkg = LiveTv.PKG; live.label = "ONCE Live"; live.system = true;
            live.launch = new Intent(h, LiveTv.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            live.banner = LiveTv.banner(h); live.color = Ui.average(live.banner);
            found.put(live.pkg, live);
            Home.App cs = new Home.App();
            cs.pkg = CastStage.PKG; cs.label = "ONCE Cast"; cs.port = true; cs.system = true; // a page of ONCE itself, like a port: no app info, nothing to suspend
            Drawable ci = Identity.castIcon(h);
            cs.banner = cls ? Tile.classicBanner(h, ci) : Tile.iconBanner(h, ci, cs.label); cs.color = Ui.average(cs.banner);
            found.put(cs.pkg, cs);
            for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(h)) {
                if (in.id.indexOf(',') >= 0) continue; // the dock is saved as a comma-separated list
                Home.App a = new Home.App();
                a.pkg = PORT + in.id; a.label = in.label; a.port = true; a.system = true;
                Drawable pi = Identity.portIcon(h);
                a.banner = cls ? Tile.classicBanner(h, pi) : Tile.iconBanner(h, pi, a.label);
                a.color = Ui.average(a.banner);
                found.put(a.pkg, a);
            }
            // Built-in modules: installed ones carry ONCE's names; missing ones still show (dimmed) and install on OK
            for (AppInstaller.App m : new AppInstaller.App[]{AppInstaller.ONMUSIC, AppInstaller.KARKADE}) {
                String ip = m.installedPkg(h);
                if (ip != null && found.containsKey(ip)) { Home.App x = found.get(ip); x.label = m.label; x.builtin = true;
                    try { x.banner = cls ? Tile.classicBanner(h, pm.getApplicationIcon(ip)) : Tile.iconBanner(h, pm.getApplicationIcon(ip), m.label); x.color = Ui.average(x.banner); } catch (Exception ignored) {} // our name, not the app's own banner
                    continue; }
                Home.App a = new Home.App();
                a.pkg = m.pkgs[0]; a.label = m.label; a.module = m; a.builtin = true; a.game = m == AppInstaller.KARKADE;
                Drawable mi = h.getDrawable(m == AppInstaller.KARKADE ? R.drawable.ic_gamepad_2 : R.drawable.ic_music);
                a.banner = cls ? Tile.classicBanner(h, mi) : Tile.iconBanner(h, mi, m.label);
                a.color = Ui.average(a.banner);
                found.put(a.pkg, a);
            }
            for (Home.App a : found.values()) ThemeArt.apply(h, pm, a); // each look draws the apps in its own icon language
            if (h.kids()) found.keySet().retainAll(Kids.apps(h));
            int cap = dockSlotCap(h);
            List<Home.App> d = new ArrayList<>();
            for (String p : dockPackages(h)) { Home.App a = found.get(p); if (a != null && !d.contains(a)) d.add(a); }
            for (int i = d.size() - 1; d.size() > cap && i >= 0; i--) if (!d.get(i).builtin && !LiveTv.PKG.equals(d.get(i).pkg)) d.remove(i); // the cap is the whole dock: drop the last regular apps
            while (d.size() > cap) d.remove(d.size() - 1);
            if (Flow.on(h)) for (Home.App a : d) a.card = a.real != null && (!a.builtin || Pack.style(h, a.pkg) != null) ? a.real : ThemeArt.drawn(h, a, ownIcon(h, pm, a), 1f); // Material Flow's app row
            List<Home.App> everything = new ArrayList<>(found.values());
            Collections.sort(everything, (x, y) -> x.label.compareToIgnoreCase(y.label));
            h.ui.post(() -> { if (!h.isDestroyed()) h.populate(d, everything, keep); });
        });
    }

    static void markRunning(Home h) {
        Set<String> recent = new HashSet<>();
        try {
            UsageStatsManager um = (UsageStatsManager) h.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            for (UsageStats s : um.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 30 * 60_000L, now))
                if (s.getLastTimeUsed() > now - 30 * 60_000L && s.getTotalTimeInForeground() > 0) recent.add(s.getPackageName());
        } catch (Exception ignored) {}
        for (Tile t : h.dockTiles) t.running(recent.contains(t.app.pkg));
    }

    static String[] recentApp(Home h) {
        try {
            UsageStatsManager um = (UsageStatsManager) h.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            UsageStats best = null;
            for (UsageStats s : um.queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, now - 7 * 86_400_000L, now)) {
                if (s.getPackageName().equals(h.getPackageName()) || s.getTotalTimeInForeground() < 30_000) continue;
                if (h.getPackageManager().getLeanbackLaunchIntentForPackage(s.getPackageName()) == null) continue;
                if (best == null || s.getLastTimeUsed() > best.getLastTimeUsed()) best = s;
            }
            if (best == null) return null;
            PackageManager pm = h.getPackageManager();
            return new String[]{best.getPackageName(), pm.getApplicationLabel(pm.getApplicationInfo(best.getPackageName(), 0)).toString()};
        } catch (Exception e) { return null; }
    }

    static void flushKidsAppUsage(Home h) {
        if (h.launchedKidsAppLabel != null && h.launchedKidsAtMs > 0L) {
            long sec = (System.currentTimeMillis() - h.launchedKidsAtMs) / 1000L;
            if (sec >= 15L && h.kids()) {
                Kids.addAppSeconds(h, h.launchedKidsAppLabel, (int) Math.min(sec, 3600L));
            }
        }
        h.launchedKidsAppLabel = null;
        h.launchedKidsAtMs = 0L;
    }
}
