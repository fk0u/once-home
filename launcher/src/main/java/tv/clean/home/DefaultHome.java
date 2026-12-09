package tv.clean.home;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

/** Making ONCE Home the TV's default home screen: the system role dialog on Android 10+, otherwise the Home-app
 *  settings, otherwise the chooser. Some Google TV builds keep their own launcher whatever is chosen. */
final class DefaultHome {
    private DefaultHome() {}

    static boolean isDefault(Activity a) {
        ResolveInfo r = a.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && a.getPackageName().equals(r.activityInfo.packageName);
    }

    /** Opens the best screen this TV has for choosing the home app. Returns false when none exists. */
    static boolean ask(Activity a) {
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
        try { a.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (Exception ignored) { return false; }
    }

    /** Once per install, after onboarding: ask if ONCE is not the default yet. */
    static void maybeAskOnce(Activity a) {
        android.content.SharedPreferences p = Cfg.p(a);
        if (p.getBoolean("default_home_asked", false) || isDefault(a)) return;
        p.edit().putBoolean("default_home_asked", true).apply();
        ask(a);
    }
}
