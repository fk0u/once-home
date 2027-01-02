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

    /** The TV's own Home that opens instead of ONCE now, whether it outranks every app or was simply chosen; null = ONCE does, or Android asks. */
    static ActivityInfo rival(Context c) {
        ActivityInfo b = boss(c);
        if (b != null) return b;
        PackageManager pm = c.getPackageManager();
        ResolveInfo r = pm.resolveActivity(HOME, PackageManager.MATCH_DEFAULT_ONLY);
        if (r == null || r.activityInfo == null || c.getPackageName().equals(r.activityInfo.packageName)) return null;
        for (ResolveInfo h : pm.queryIntentActivities(HOME, PackageManager.MATCH_DEFAULT_ONLY)) // Android's own "which one?" page is not a Home
            if (h.activityInfo != null && h.priority >= 0 && h.activityInfo.packageName.equals(r.activityInfo.packageName)) return r.activityInfo;
        return null;
    }

    /** Every page of [rival] that is a Home: Google TV has more than one, and switches between them. */
    static java.util.Set<String> pages(Context c, ActivityInfo rival) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(HOME).setPackage(rival.packageName), PackageManager.MATCH_DISABLED_COMPONENTS)) {
            if (r.activityInfo == null) continue;
            out.add(r.activityInfo.name);
            if (r.activityInfo.targetActivity != null) out.add(r.activityInfo.targetActivity);
        }
        out.add(rival.name); if (rival.targetActivity != null) out.add(rival.targetActivity);
        return out;
    }

    /** The phone app's install granted this over USB debugging: then ONCE can switch its helper on itself, once the person says so. */
    static boolean canAllow(Context c) { return c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED; }

    /** Switches [Keys] on beside whatever else is on. Only after the person chose it on [AppKeysSheet]. */
    static boolean allow(Context c) {
        if (!canAllow(c)) return false;
        try {
            android.content.ContentResolver cr = c.getContentResolver();
            android.content.ComponentName me = new android.content.ComponentName(c, Keys.class);
            String have = android.provider.Settings.Secure.getString(cr, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            boolean there = false;
            if (have != null) for (String s : have.split(":")) there |= me.equals(android.content.ComponentName.unflattenFromString(s));
            if (!there) android.provider.Settings.Secure.putString(cr, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    have == null || have.isEmpty() ? me.flattenToString() : have + ":" + me.flattenToString());
            return android.provider.Settings.Secure.putInt(cr, android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        } catch (RuntimeException e) { tech.kousozo.tahoetv.core.DiagLog.error("home", "izin tombol Home", e); return false; }
    }

    /** The person wants the Home button to open ONCE although the TV's own Home stays the default. */
    static boolean wanted(Context c) { return Cfg.p(c).getBoolean("home_key", false); }
    static void want(Context c, boolean on) {
        Cfg.p(c).edit().putBoolean("home_key", on).apply();
        Keys k = Keys.inst; if (k != null) k.watchHome();
    }
    /** The Home button opens ONCE, one way or the other. */
    static boolean works(Context c) { return isDefault(c) || wanted(c) && Keys.inst != null; }

    private static long asked; // when Android's own question was opened; 0 = not waiting for an answer

    /** Back on Home after Android's own question. Many TVs show nothing there, or don't keep the choice: then offer the way that always works. */
    static void back(Home a) {
        long t = asked; asked = 0;
        if (t == 0 || android.os.SystemClock.elapsedRealtime() - t > 300_000L) return;
        a.ui.postDelayed(() -> { if (a.isResumedNow() && a.sheet == null && a.profiles == null && !works(a)) a.openSheet(new AppKeysSheet(a, true)); }, 800); // the choice may still be being saved
    }

    /** Opens the best way this TV has. Returns false when none exists. */
    static boolean ask(Home a) {
        if (boss(a) != null) { a.closeSheet(); a.openSheet(new AppKeysSheet(a, true)); return true; }
        asked = android.os.SystemClock.elapsedRealtime();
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
        catch (Exception ignored) { asked = 0; a.closeSheet(); a.openSheet(new AppKeysSheet(a, true)); return true; }
    }

    /** The TV has started. Some go back to their own Home each time; nothing of ONCE ran then, so it never noticed. Opens ONCE, which then asks. */
    static void started(Context c) {
        if (!tech.kousozo.tahoetv.core.HomePlace.openAtStart(Cfg.p(c).getBoolean("was_home", false), isDefault(c), wanted(c), Rescue.tripped(c))) return;
        tech.kousozo.tahoetv.core.DiagLog.add("home", "TV menyala dengan beranda bawaannya → ONCE dibuka");
        try { c.startActivity(new Intent(c, Home.class).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } // Android 10+: only with the overlay permission
        catch (RuntimeException e) { tech.kousozo.tahoetv.core.DiagLog.error("home", "buka setelah TV menyala", e); }
    }

    private static boolean noted;

    /** Once per install, after onboarding: ask if ONCE is not the default yet. Once more on a TV whose own Home always wins, where the first question led nowhere before 4.1,
     *  and once more after ONCE lost the place it had: Android forgets the choice when an app is updated on some TVs. */
    static void maybeAskOnce(Home a) {
        if (noted) return; // once per start is enough
        noted = true;
        ActivityInfo boss = boss(a);
        boolean mine = isDefault(a);
        tech.kousozo.tahoetv.core.DiagLog.add("home", mine ? "ONCE beranda bawaan" : "beranda bawaan TV: " + (boss == null ? "belum dipilih" : boss.packageName) + " · tombol Home ke ONCE: " + (works(a) ? "ya" : "tidak"));
        android.content.SharedPreferences p = Cfg.p(a);
        if (mine) { p.edit().putBoolean("was_home", true).apply(); return; }
        if (works(a) || a.guest() || a.kids()) return;
        String key = boss == null ? "default_home_asked" : "home_key_asked";
        boolean lost = p.getBoolean("was_home", false);
        if (p.getBoolean(key, false) && !lost) return;
        int losses = p.getInt("home_lost", 0) + (lost ? 1 : 0);
        p.edit().putBoolean(key, true).remove("was_home").putInt("home_lost", losses).apply();
        if (tech.kousozo.tahoetv.core.HomePlace.offerHelper(losses)) { a.closeSheet(); a.openSheet(new AppKeysSheet(a, true)); } // this TV does not keep the choice
        else ask(a);
    }
}
