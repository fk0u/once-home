package tv.clean.home;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.TextClock;

/**
 * ONCE+ Hospitality home screen: room-oriented, one row of big tiles (ONCE Live, Karkade, OnMusic, Apps, Settings).
 * Karkade and OnMusic are separate apps: their tiles stay dimmed until installed, and pressing one installs it.
 */
public class GuestHome extends Activity {
    private int dp;
    private TextView status, roomLine, infoLine;
    private View defaultBanner;
    private Tile karkade, onmusic;
    private final BroadcastReceiver pkgChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshTiles(); }
    };

    private static final class Tile { LinearLayout v; TextView sub; AppInstaller.App app; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(32), dp(48), dp(28));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF1B1410, 0xFF0C0A09, 0xFF050505}));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        roomLine = text("", 30, 0xFFFFFFFF, true);
        infoLine = text("", 15, 0xFFCBB89A, false);
        who.addView(roomLine); who.addView(infoLine);
        top.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm"); clock.setFormat12Hour("HH:mm");
        clock.setTextSize(40); clock.setTextColor(0xFFFFFFFF); clock.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(clock);
        root.addView(top);

        TextView banner = text("Jadikan ONCE+ layar utama TV ini  ›", 15, 0xFF1B1410, true);
        banner.setPadding(dp(18), dp(10), dp(18), dp(10));
        banner.setBackground(round(0xFFF2B260, 0, dp(20)));
        banner.setFocusable(true);
        banner.setOnClickListener(v -> askDefaultLauncher());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = dp(16);
        root.addView(banner, blp);
        defaultBanner = banner;

        View spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.addView(tile(R.drawable.ic_tv, "LIVE TV", "Siaran TV langsung", null, () -> startSafe(new Intent(this, Live.class))).v);
        karkade = tile(R.drawable.ic_gamepad_2, "GAMES", "", AppInstaller.KARKADE, null);
        onmusic = tile(R.drawable.ic_music, "OnMusic", "", AppInstaller.ONMUSIC, null);
        row.addView(karkade.v); row.addView(onmusic.v);
        row.addView(tile(R.drawable.ic_layout_grid, "Aplikasi", "Semua aplikasi", null, () -> startSafe(new Intent(this, Home.class))).v);
        row.addView(tile(R.drawable.ic_settings, "Pengaturan", "Wi-Fi, suara, layar", null,
                () -> startSafe(new Intent(android.provider.Settings.ACTION_SETTINGS))).v);
        root.addView(row);

        status = text("", 15, 0xFFCBB89A, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(18), 0, 0);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addDataScheme("package");
        registerReceiver(pkgChanged, f);
        AppInstaller.refreshCatalog(this);
        if (AppInstaller.isDeviceOwner(this)) lockAsHome();
    }

    @Override protected void onResume() {
        super.onResume();
        android.content.SharedPreferences p = AppInstaller.prefs(this);
        String room = p.getString("room", "");
        String hotel = p.getString("hotel", "");
        roomLine.setText(p.getString("welcome", "").isEmpty() ? (room.isEmpty() ? "Selamat datang" : "Selamat datang · Kamar " + room) : p.getString("welcome", ""));
        String wifi = p.getString("wifi", "");
        infoLine.setText(hotel + (hotel.isEmpty() || wifi.isEmpty() ? "" : "   ·   ") + (wifi.isEmpty() ? "" : "Wi-Fi: " + wifi));
        defaultBanner.setVisibility(isDefaultHome() ? View.GONE : View.VISIBLE);
        refreshTiles();
    }

    @Override protected void onDestroy() { unregisterReceiver(pkgChanged); super.onDestroy(); }

    @Override public void onBackPressed() { /* this is home: back stays here */ }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_GUIDE || k == KeyEvent.KEYCODE_TV) { startSafe(new Intent(this, Live.class)); return true; }
        return super.onKeyDown(k, e);
    }

    private void refreshTiles() {
        for (Tile t : new Tile[]{karkade, onmusic}) {
            boolean has = t.app.installedPkg(this) != null;
            t.v.setAlpha(has ? 1f : 0.4f);
            t.sub.setText(has ? "Buka" : "Tekan untuk memasang");
        }
    }

    private Tile tile(int icon, String label, String sub, AppInstaller.App app, Runnable open) {
        Tile t = new Tile();
        t.app = app;
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), dp(22), dp(16), dp(18));
        v.setFocusable(true);
        v.setBackground(round(0x22FFFFFF, 0x22FFFFFF, dp(22)));
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(0xFFFFFFFF);
        v.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = text(label, 19, 0xFFFFFFFF, true);
        name.setPadding(0, dp(12), 0, dp(2));
        v.addView(name);
        t.sub = text(sub, 12, 0xFFCBB89A, false);
        v.addView(t.sub);
        v.setOnFocusChangeListener((x, has) -> {
            x.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(120).start();
            x.setBackground(round(has ? 0x44F2B260 : 0x22FFFFFF, has ? 0xFFF2B260 : 0x22FFFFFF, dp(22)));
        });
        v.setOnClickListener(x -> {
            if (app == null) { open.run(); return; }
            String pkg = app.installedPkg(this);
            Intent launch = pkg == null ? null : getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if (launch == null && pkg != null) launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) { startSafe(launch); return; }
            AppInstaller.install(this, app, s -> { status.setText(s); android.util.Log.i("ONCE+", s); });
        });
        // equal shares of the row, so five tiles fit any TV width / density
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(8), 0, dp(8), 0);
        v.setLayoutParams(lp);
        t.v = v;
        return t;
    }

    // ---- default launcher ----

    private boolean isDefaultHome() {
        ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
    }

    /** Guided prompt: the role dialog on Android 10+, otherwise the Home-app settings, otherwise the system chooser. */
    private void askDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                try { startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 7); return; } catch (Exception ignored) { /* fall through */ }
            }
        }
        status.setText("Pilih \"ONCE+\" lalu \"Selalu\" agar tombol Home membuka layar ini");
        Intent[] tries = {
            new Intent(android.provider.Settings.ACTION_HOME_SETTINGS),
            new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
            Intent.createChooser(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "Layar utama"),
        };
        for (Intent i : tries) {
            try { startActivity(i); return; } catch (Exception notOnThisTv) { /* next */ }
        }
        status.setText("Atur lewat adb: lihat docs/HOSPITALITY.md");
    }

    /** Device owner (hotel provisioning): make this the HOME activity without asking anyone. */
    private void lockAsHome() {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
            IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addCategory(Intent.CATEGORY_DEFAULT);
            dpm.addPersistentPreferredActivity(new ComponentName(this, HotelAdmin.class), home, new ComponentName(this, GuestHome.class));
        } catch (Exception e) { tech.kousozo.tahoetv.core.DiagLog.INSTANCE.add("hospitality", "lockAsHome: " + e.getMessage()); }
    }

    // ---- small helpers ----

    private void startSafe(Intent i) {
        try { startActivity(i); } catch (Exception e) { status.setText("Tidak bisa dibuka di TV ini"); }
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable round(int fill, int stroke, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(r);
        if (stroke != 0) g.setStroke(Math.max(1, dp), stroke);
        return g;
    }

    private int dp(int v) { return v * dp; }
}
