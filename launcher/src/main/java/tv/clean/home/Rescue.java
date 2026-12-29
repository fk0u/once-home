package tv.clean.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** When Home closed three times in a row before it had run for half a minute, the TV would only show black. This plain page
 *  comes instead, with the way back to the TV's own Home. It runs in its own process and uses nothing else of ONCE on
 *  purpose (no theme, no pictures, no I18n): whatever breaks Home must not break this. */
public class Rescue extends Activity {
    private static final int TIMES = 3;
    private static final long FINE_MS = 30_000;
    private static final String[] STOCK = {"com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher", "com.google.android.leanbacklauncher"};

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("rescue", MODE_PRIVATE); }

    /** Counts this start of Home; true when the ones before it all ended too soon. */
    static boolean needed(Context c) {
        try {
            int n = p(c).getInt("starts", 0);
            if (n >= TIMES) { fine(c); return true; } // the next start tries Home again
            p(c).edit().putInt("starts", n + 1).commit(); // now, not later: the crash may be a moment away
            Context app = c.getApplicationContext();
            new Handler(Looper.getMainLooper()).postDelayed(() -> fine(app), FINE_MS);
        } catch (RuntimeException ignored) { }
        return false;
    }

    /** Home runs, or was left the normal way. */
    static void fine(Context c) { try { p(c).edit().putInt("starts", 0).commit(); } catch (RuntimeException ignored) { } }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String lang = java.util.Locale.getDefault().getLanguage();
        boolean id = lang.equals("in") || lang.equals("id") || lang.equals("ms");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.rgb(16, 18, 22));
        int pad = (int) (48 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, pad / 2);
        text(box, id ? "ONCE terus menutup di TV ini" : "ONCE keeps closing on this TV", 26);
        text(box, id ? "Kamu bisa mencoba lagi, atau menyalakan layar utama bawaan TV: buka halamannya di bawah, lalu pilih Aktifkan."
                : "You can try again, or switch the TV's own home screen back on: open its page below, then choose Enable.", 16);
        for (String s : STOCK) {
            try {
                String name = getPackageManager().getApplicationInfo(s, 0).loadLabel(getPackageManager()).toString();
                button(box, (id ? "Buka " : "Open ") + name, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + s)));
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        button(box, id ? "Semua aplikasi di TV" : "All apps on the TV", new Intent(Settings.ACTION_APPLICATION_SETTINGS));
        button(box, id ? "Setelan TV" : "TV settings", new Intent(Settings.ACTION_SETTINGS));
        Button again = button(box, id ? "Coba ONCE lagi" : "Try ONCE again", null);
        again.setOnClickListener(v -> { startActivity(new Intent(this, Home.class)); finish(); });
        setContentView(box);
        box.getChildAt(2).requestFocus();
    }

    private void text(LinearLayout box, String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, sp);
        box.addView(t);
    }

    private Button button(LinearLayout box, String s, Intent open) {
        Button x = new Button(this);
        x.setText(s); x.setAllCaps(false); x.setFocusable(true);
        if (open != null) x.setOnClickListener(v -> { try { startActivity(open); } catch (RuntimeException e) { x.setText(s + " ✗"); } });
        box.addView(x, new LinearLayout.LayoutParams((int) (360 * getResources().getDisplayMetrics().density), LinearLayout.LayoutParams.WRAP_CONTENT));
        return x;
    }
}
