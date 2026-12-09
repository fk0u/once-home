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
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * ONCE+ Hospitality home screen (the room's HOME): the hotel's branding, a personal greeting for the guest,
 * Channel 0 (the hotel's own channel) and one row of tiles: LIVE TV, VIDEO, GAMES, MUSIC, INFO & PROMO, FASILITAS,
 * MENU & PESAN, BANTUAN. Everything hotel-specific comes from the room bundle (Hosp), set in the hotel dashboard.
 * GAMES (Karkade) and MUSIC (OnMusic) are separate apps: dimmed until installed, pressing one installs it.
 */
public class GuestHome extends Activity {
    private int dp, accent = 0xFFFF8A5C;
    private TextView status, roomLine, greetLine, subLine, brandName, brandSub, ch0Title, ch0Sub;
    private ImageView logo;
    private View defaultBanner, ch0Card;
    private Tile games, music;
    private Hosp.Live live;
    private JSONObject bundle = new JSONObject();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 15 * 60_000L); }
    };
    private final BroadcastReceiver pkgChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshTiles(); }
    };

    private static final class Tile { LinearLayout v; TextView sub; AppInstaller.App app; GradientDrawable bg; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(28), dp(48), dp(20));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF231710, 0xFF0D0F14, 0xFF07080D}));

        // top bar: hotel brand · clock
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setClipToOutline(true);
        top.addView(logo, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.setPadding(dp(12), 0, 0, 0);
        brandName = text("", 17, 0xFFFFFFFF, true);
        brandSub = text("", 12, 0x99F7F8FA, false);
        who.addView(brandName); who.addView(brandSub);
        top.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm"); clock.setFormat12Hour("HH:mm");
        clock.setTextSize(30); clock.setTextColor(0xFFFFFFFF); clock.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(clock);
        root.addView(top);

        TextView banner = text("Jadikan ONCE+ layar utama TV ini  ›", 14, 0xFF2A0E03, true);
        banner.setPadding(dp(16), dp(8), dp(16), dp(8));
        banner.setBackground(round(0xFFF2B260, 0, dp(20)));
        banner.setFocusable(true);
        banner.setOnClickListener(v -> askDefaultLauncher());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = dp(10);
        root.addView(banner, blp);
        defaultBanner = banner;

        // greeting + Channel 0
        LinearLayout mid = new LinearLayout(this);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout greet = new LinearLayout(this);
        greet.setOrientation(LinearLayout.VERTICAL);
        roomLine = text("", 13, accent, true);
        greetLine = text("Selamat datang", 38, 0xFFFFFFFF, true);
        greetLine.setPadding(0, dp(6), 0, dp(8));
        subLine = text("", 15, 0xCCF7F8FA, false);
        greet.addView(roomLine); greet.addView(greetLine); greet.addView(subLine);
        mid.addView(greet, new LinearLayout.LayoutParams(0, -2, 1));

        FrameLayout ch0 = new FrameLayout(this);
        GradientDrawable chBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF6B3D21, 0xFF141A29});
        chBg.setCornerRadius(dp(20));
        ch0.setBackground(chBg);
        LinearLayout chCol = new LinearLayout(this);
        chCol.setOrientation(LinearLayout.VERTICAL);
        chCol.setGravity(Gravity.BOTTOM);
        chCol.setPadding(dp(20), dp(16), dp(20), dp(18));
        TextView live = text("CH 0", 12, 0xFFFFFFFF, true);
        live.setPadding(dp(10), dp(4), dp(10), dp(4));
        live.setBackground(round(0xFFFF453A, 0, dp(99)));
        chCol.addView(live, new LinearLayout.LayoutParams(-2, -2));
        ch0Title = text("Channel hotel", 20, 0xFFFFFFFF, true);
        ch0Title.setPadding(0, dp(8), 0, dp(2));
        ch0Sub = text("Tekan OK atau 0 untuk menonton", 13, 0xCCF7F8FA, false);
        chCol.addView(ch0Title); chCol.addView(ch0Sub);
        ch0.addView(chCol, new FrameLayout.LayoutParams(-1, -1));
        ch0.setFocusable(true);
        ch0.setOnFocusChangeListener((v, has) -> {
            chBg.setStroke(has ? dp * 3 : 0, accent);
            v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(120).start();
        });
        ch0.setOnClickListener(v -> playChannel0());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(380), dp(214));
        cl.leftMargin = dp(24);
        mid.addView(ch0, cl);
        ch0Card = ch0;
        mid.setClipChildren(false); root.setClipChildren(false); root.setClipToPadding(false); // let focused cards grow
        root.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));

        // tiles
        LinearLayout row = new LinearLayout(this);
        row.addView(tile(R.drawable.ic_tv, "LIVE TV", "Siaran langsung", null, () -> startSafe(new Intent(this, Live.class))).v);
        row.addView(tile(R.drawable.ic_play, "VIDEO", "Film on-demand", null, () -> screen("vod")).v);
        games = tile(R.drawable.ic_gamepad_2, "GAMES", "", AppInstaller.KARKADE, null);
        music = tile(R.drawable.ic_music, "MUSIC", "", AppInstaller.ONMUSIC, null);
        row.addView(games.v); row.addView(music.v);
        row.addView(tile(R.drawable.ic_info, "INFO & PROMO", "Hotel & penawaran", null, () -> screen("info")).v);
        row.addView(tile(R.drawable.ic_map_pin, "FASILITAS", "Kolam, gym, spa", null, () -> screen("facilities")).v);
        row.addView(tile(R.drawable.ic_sparkles, "MENU & PESAN", "Room service", null, () -> screen("menu")).v);
        row.addView(tile(R.drawable.ic_bell, "BANTUAN", "Panggil staf", null, () -> screen("help")).v);
        root.addView(row);

        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(0, dp(12), 0, 0);
        status = text("", 13, 0x99F7F8FA, false);
        foot.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        TextView more = text("Semua aplikasi · Pengaturan  ›", 13, 0x99F7F8FA, false);
        more.setFocusable(true);
        more.setPadding(dp(8), dp(4), dp(8), dp(4));
        more.setOnFocusChangeListener((v, has) -> ((TextView) v).setTextColor(has ? 0xFFFFFFFF : 0x99F7F8FA));
        more.setOnClickListener(v -> startSafe(new Intent(this, Home.class)));
        foot.addView(more);
        root.addView(foot);
        setContentView(root);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addDataScheme("package");
        registerReceiver(pkgChanged, f);
        AppInstaller.refreshCatalog(this);
        if (AppInstaller.isDeviceOwner(this)) lockAsHome();
        render(Hosp.cached(this));
    }

    @Override protected void onResume() {
        super.onResume();
        defaultBanner.setVisibility(isDefaultHome() ? View.GONE : View.VISIBLE);
        refreshTiles();
        ui.removeCallbacks(refresher);
        ui.post(refresher);
        live = Hosp.Live.start(this, this::refresh); // dashboard changes show up within a second
    }

    @Override protected void onPause() {
        ui.removeCallbacks(refresher);
        if (live != null) { live.stop(); live = null; }
        super.onPause();
    }

    @Override protected void onDestroy() { unregisterReceiver(pkgChanged); super.onDestroy(); }

    @Override public void onBackPressed() { /* this is home: back stays here */ }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_TV || k == KeyEvent.KEYCODE_GUIDE || k == KeyEvent.KEYCODE_0) { playChannel0(); return true; }
        return super.onKeyDown(k, e);
    }

    private void refresh() {
        Hosp.refresh(this, this::render, err -> {
            if (!Hosp.enrolled(this)) status.setText("TV belum terhubung ke hotel · minta staf menjalankan pendaftaran");
            else status.setText("Offline · menampilkan data terakhir");
        });
    }

    private void render(JSONObject b) {
        bundle = b;
        android.content.SharedPreferences p = Hosp.prefs(this);
        JSONObject br = b.optJSONObject("branding");
        accent = Hosp.accent(b);
        String name = br != null && !br.optString("name").isEmpty() ? br.optString("name") : p.getString("hotel", "ONCE+");
        brandName.setText(name.toUpperCase());
        brandSub.setText(br != null ? br.optString("subtitle") : "");
        GradientDrawable dot = round(accent, 0, dp(20));
        logo.setBackground(dot);
        logo.setImageDrawable(null);
        if (br != null && !br.optString("logo_url").isEmpty()) Logos.fetchAsync(br.optString("logo_url"), logo::setImageBitmap);

        String room = Hosp.room(this);
        JSONObject guest = b.optJSONObject("guest");
        String checkout = guest != null ? guest.optString("checkout") : "";
        roomLine.setTextColor(accent);
        roomLine.setText(room.isEmpty() ? "" : "KAMAR " + room);
        String greeting = b.optString("greeting", "");
        if (greeting.isEmpty()) greeting = p.getString("welcome", "Selamat datang");
        greetLine.setText(greeting);
        String wifi = b.optString("wifi", p.getString("wifi", ""));
        StringBuilder sub = new StringBuilder();
        if (!checkout.isEmpty()) sub.append("Check-out ").append(checkout);
        if (!wifi.isEmpty()) sub.append(sub.length() > 0 ? "   ·   " : "").append("Wi-Fi ").append(wifi);
        subLine.setText(sub);

        JSONArray ch = Hosp.list(b, "channel0");
        JSONArray promos = Hosp.list(b, "promos");
        if (promos.length() > 0) ch0Title.setText(promos.optJSONObject(0).optString("title"));
        else if (ch.length() > 0) ch0Title.setText(ch.optJSONObject(0).optString("title", "Channel hotel"));
        ch0Sub.setText(ch.length() > 0 ? "Channel 0 · tekan OK atau angka 0" : "Channel hotel belum diisi");
        if (Hosp.enrolled(this) && b.length() > 0) status.setText("");
    }

    private void playChannel0() {
        JSONArray ch = Hosp.list(bundle, "channel0");
        if (ch.length() == 0) { status.setText("Channel 0 belum diisi oleh hotel"); return; }
        startSafe(new Intent(this, HospPlayer.class).putExtra("items", ch.toString()).putExtra("loop", true));
    }

    private void screen(String mode) { startSafe(new Intent(this, HospScreen.class).putExtra("mode", mode)); }

    private void refreshTiles() {
        for (Tile t : new Tile[]{games, music}) {
            boolean has = t.app.installedPkg(this) != null;
            t.v.setAlpha(has ? 1f : 0.4f);
            t.sub.setText(has ? (t == music ? "OnMusic" : "Karkade") : "Tekan untuk memasang");
        }
    }

    private Tile tile(int icon, String label, String sub, AppInstaller.App app, Runnable open) {
        Tile t = new Tile();
        t.app = app;
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(6), dp(14), dp(6), dp(12));
        v.setFocusable(true);
        t.bg = round(0x17FFFFFF, 0x1FFFFFFF, dp(18));
        v.setBackground(t.bg);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(0xFFFFFFFF);
        v.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView name = text(label, 13, 0xFFFFFFFF, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(8), 0, dp(2));
        v.addView(name);
        t.sub = text(sub, 10, 0x99F7F8FA, false);
        t.sub.setGravity(Gravity.CENTER);
        v.addView(t.sub);
        v.setOnFocusChangeListener((x, has) -> {
            x.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(120).start();
            t.bg.setColor(has ? (accent & 0x00FFFFFF) | 0x38000000 : 0x17FFFFFF);
            t.bg.setStroke(has ? dp * 2 : Math.max(1, dp), has ? accent : 0x1FFFFFFF);
        });
        v.setOnClickListener(x -> {
            if (app == null) { open.run(); return; }
            String pkg = app.installedPkg(this);
            Intent launch = pkg == null ? null : getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if (launch == null && pkg != null) launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) { startSafe(launch); return; }
            AppInstaller.install(this, app, s -> { status.setText(s); android.util.Log.i("ONCE+", s); });
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(5), 0, dp(5), 0);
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
