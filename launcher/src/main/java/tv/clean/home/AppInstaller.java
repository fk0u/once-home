package tv.clean.home;

import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

/**
 * ONCE+ Hospitality: downloads a companion app's APK (Karkade, OnMusic) and installs it through a PackageInstaller
 * session. Silent when ONCE+ is the device owner (hotel provisioning); otherwise Android shows one confirm screen.
 * APK URLs come from the control plane (GET /api/public/hospitality-apps), falling back to the built-in defaults.
 */
final class AppInstaller {
    interface Progress { void on(String text); }

    static final class App {
        final String id, label, defaultUrl, defaultSha;
        final String[] pkgs; // current id first; older builds may still ship an earlier one
        App(String id, String label, String defaultUrl, String defaultSha, String... pkgs) {
            this.id = id; this.pkgs = pkgs; this.label = label; this.defaultUrl = defaultUrl; this.defaultSha = defaultSha;
        }
        /** The installed package of this app, or null. */
        String installedPkg(Context c) { for (String p : pkgs) if (installed(c, p)) return p; return null; }
    }

    static final App KARKADE = new App("karkade", "Karkade", BuildConfig.KARKADE_APK_URL, BuildConfig.KARKADE_APK_SHA256, ArcadeActivity.ARCADE_PKG, "tech.kousozo.tahoe.arcade");
    static final App ONMUSIC = new App("onmusic", "Music", BuildConfig.ONMUSIC_APK_URL, BuildConfig.ONMUSIC_APK_SHA256, "com.mochyy.mochymusic.tv");

    private AppInstaller() {}

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    static boolean isDeviceOwner(Context c) {
        DevicePolicyManager dpm = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isDeviceOwnerApp(c.getPackageName());
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("hospitality", 0); }

    /** Fetches the URL table from the control plane and caches it; quiet on failure (cached / default URLs stay). */
    private static long catalogAt;
    static void refreshCatalog(Context c) {
        long now = System.currentTimeMillis();
        if (now - catalogAt < 6 * 60 * 60_000L) return; // Home calls this on every return
        catalogAt = now;
        Net.bg.execute(() -> {
            HttpURLConnection h = null;
            try {
                String base = tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl().replaceAll("/+$", "");
                h = (HttpURLConnection) new URL(base + "/api/public/hospitality-apps").openConnection();
                h.setConnectTimeout(8000); h.setReadTimeout(8000);
                if (h.getResponseCode() != 200) return;
                StringBuilder sb = new StringBuilder();
                try (InputStream in = h.getInputStream()) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) sb.append(new String(b, 0, n, "UTF-8")); }
                JSONObject o = new JSONObject(sb.toString());
                SharedPreferences.Editor e = prefs(c).edit();
                for (App a : new App[]{KARKADE, ONMUSIC}) {
                    JSONObject x = o.optJSONObject(a.id);
                    if (x == null) continue;
                    e.putString("url_" + a.id, x.optString("url", "")).putString("sha_" + a.id, x.optString("sha256", ""));
                }
                e.apply();
            } catch (Exception ignored) {
                // offline: keep what we have
            } finally { if (h != null) h.disconnect(); }
        });
    }

    /** {url, sha256}: the control plane's pair if it set a URL, else the built-in pair. Never mixes the two. */
    static String[] source(Context c, App a) {
        String u = prefs(c).getString("url_" + a.id, "");
        if (u.isEmpty()) return new String[]{a.defaultUrl, a.defaultSha};
        return new String[]{u, prefs(c).getString("sha_" + a.id, "")};
    }

    private static String t(Context c, String key, Object... args) { return tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(c).getLanguage(), key, args); }

    /** Downloads and installs [a]; reports progress on the UI thread via [p]. */
    static void install(android.app.Activity act, App a, Progress p) {
        if (!BuildConfig.SELF_UPDATE) { // store builds never install APKs themselves: open the store listing
            try { act.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + a.pkgs[0])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { p.on(a.label + ": pasang dari toko aplikasi Anda"); }
            return;
        }
        String[] src = source(act, a);
        String url = src[0], sha = src[1] == null ? "" : src[1].trim().toLowerCase();
        if (url == null || url.isEmpty()) { p.on(a.label + ": alamat unduhan belum diatur di panel admin"); return; }
        // Silent installs need integrity: https only, and a SHA-256 for every APK (set together in the admin panel).
        if (!url.startsWith("https://")) { p.on(a.label + ": alamat unduhan harus https"); return; }
        if (!sha.matches("[0-9a-f]{64}")) { p.on(a.label + ": SHA-256 belum diatur di panel admin"); return; }
        if (!isDeviceOwner(act) && !About.ensureInstallPermission(act, null)) { p.on(t(act, "update.allow_install")); return; }
        p.on(a.label + ": " + t(act, "update.downloading"));
        Net.bg.execute(() -> {
            try {
                File apk = new File(act.getCacheDir(), "hosp-" + a.id + ".apk");
                int[] last = {-1};
                tech.kousozo.tahoetv.core.Updates.download(url, apk, sha, pct -> {
                    if (pct == last[0]) return kotlin.Unit.INSTANCE;
                    last[0] = pct;
                    act.runOnUiThread(() -> p.on(a.label + ": " + t(act, "update.downloading_pct", pct)));
                    return kotlin.Unit.INSTANCE;
                });
                act.runOnUiThread(() -> p.on(a.label + ": " + t(act, "update.install_confirm")));
                commit(act, apk, a);
            } catch (Exception e) {
                act.runOnUiThread(() -> p.on(a.label + ": " + t(act, "update.failed", e.getMessage())));
            }
        });
    }

    private static void commit(Context c, File apk, App a) throws Exception {
        // The file must be the app we meant to install (one of a.pkgs), whatever the catalog URL served.
        android.content.pm.PackageInfo info = c.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        boolean ok = false;
        if (info != null) for (String p : a.pkgs) ok |= p.equals(info.packageName);
        if (!ok) {
            apk.delete();
            throw new SecurityException("paket tidak dikenal (" + (info == null ? "bukan APK" : info.packageName) + ")");
        }
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (Build.VERSION.SDK_INT >= 26) params.setInstallReason(PackageManager.INSTALL_REASON_USER);
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(params);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream o = s.openWrite(a.id, 0, apk.length()); InputStream i = new FileInputStream(apk)) {
                byte[] b = new byte[64 * 1024]; int n;
                while ((n = i.read(b)) > 0) o.write(b, 0, n);
                s.fsync(o);
            }
            Intent done = new Intent(c, Done.class).setPackage(c.getPackageName()).putExtra("label", a.label).putExtra("file", apk.getAbsolutePath()).putExtra("pkg", info.packageName);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, done, flags).getIntentSender());
        }
    }

    public static class Done extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            String label = String.valueOf(i.getStringExtra("label"));
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            String f = i.getStringExtra("file");
            if (f != null) new File(f).delete(); // free the cache on a 1 GB stick
            if (st == PackageInstaller.STATUS_SUCCESS) { // installed from its tile: open it, as the viewer asked for the app
                String pkg = i.getStringExtra("pkg");
                Intent open = pkg == null ? null : c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if (open == null && pkg != null) open = c.getPackageManager().getLaunchIntentForPackage(pkg);
                if (open != null) try { c.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            }
            String msg = st == PackageInstaller.STATUS_SUCCESS ? label + ": " + t(c, "tv.about_ready_use")
                    : label + ": " + t(c, "update.failed", i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            android.util.Log.i("ONCE+", msg);
            Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
        }
    }
}
