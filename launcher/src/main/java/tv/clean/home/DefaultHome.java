package tv.clean.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

/** Making ONCE Home the TV's default home screen. Where the TV's own Home outranks every installed app (Google's does), no
 *  dialog and no choice can change it: there ONCE answers the Home button itself ([Keys]), or the phone app switches that Home off. */
final class DefaultHome {
    private DefaultHome() {}
    private static final Intent HOME = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);

    static boolean isDefault(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(HOME, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && c.getPackageName().equals(r.activityInfo.packageName);
    }

    /** The TV's own Home when it asks for a higher priority than an installed app may have (0): Android then opens it without asking. Null = free to choose. */
    static ActivityInfo boss(Context c) {
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(HOME, PackageManager.MATCH_DEFAULT_ONLY))
            if (r.priority > 0 && r.activityInfo != null && !c.getPackageName().equals(r.activityInfo.packageName)) return r.activityInfo;
        return null;
    }

    /** The person wants the Home button to open ONCE although the TV's own Home stays the default. */
    static boolean wanted(Context c) { return Cfg.p(c).getBoolean("home_key", false); }
    static void want(Context c, boolean on) {
        Cfg.p(c).edit().putBoolean("home_key", on).apply();
        Keys k = Keys.inst; if (k != null) k.watchHome();
    }
    /** The Home button opens ONCE, one way or the other. */
    static boolean works(Context c) { return isDefault(c) || wanted(c) && Keys.inst != null; }

    /** Opens the best way this TV has. Returns false when none exists. */
    static boolean ask(Home a) {
        if (boss(a) != null) { a.closeSheet(); a.openSheet(new AppKeysSheet(a, true)); return true; }
        if (Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = a.getSystemService(android.app.role.RoleManager.class);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                try { a.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 7101); return true; }
                catch (Exception ignored) { /* next */ }
            }
        }
        Intent[] tries = {
                new Intent(android.provider.Settings.ACTION_HOME_SETTINGS),
                new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
        };
        for (Intent i : tries) {
            ResolveInfo r = a.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            // Android TV Settings maps these to an EmptyStubActivity that shows nothing: skip it
            if (r == null || r.activityInfo == null || r.activityInfo.name.contains("Stub")) continue;
            try { a.startActivity(i); return true; } catch (Exception notOnThisTv) { /* next */ }
        }
        // No settings screen: the HOME intent itself shows the system's "Always / Just once" picker while no default is set
        try { a.startActivity(new Intent(HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (Exception ignored) { return false; }
    }

    private static boolean noted;

    /** Once per install, after onboarding: ask if ONCE is not the default yet. Once more on a TV whose own Home always wins, where the first question led nowhere before 4.1. */
    static void maybeAskOnce(Home a) {
        if (noted) return; // once per start is enough
        noted = true;
        ActivityInfo boss = boss(a);
        boolean mine = isDefault(a);
        tech.kousozo.tahoetv.core.DiagLog.add("home", mine ? "ONCE beranda bawaan" : "beranda bawaan TV: " + (boss == null ? "belum dipilih" : boss.packageName) + " · tombol Home ke ONCE: " + (works(a) ? "ya" : "tidak"));
        if (mine || works(a) || a.guest() || a.kids()) return;
        String key = boss == null ? "default_home_asked" : "home_key_asked";
        android.content.SharedPreferences p = Cfg.p(a);
        if (p.getBoolean(key, false)) return;
        p.edit().putBoolean(key, true).apply();
        ask(a);
    }
}
