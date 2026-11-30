package tv.clean.home;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Tahoe Arcade "Coming Soon" screen inside Tahoe TV.
 * Tahoe Arcade is developed independently at fk0u/tahoe-arcade so Tahoe TV stays slim and stable.
 */
public class ArcadeActivity extends Activity {
    public static final String ARCADE_PKG = "tech.kousozo.tahoe.arcade";

    private final List<TextView> buttons = new ArrayList<>();
    private int focusIdx = 0;
    private int dp1;
    private Intent installedPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp1 = Math.max(1, Math.round(getResources().getDisplayMetrics().density));

        PackageManager pm = getPackageManager();
        installedPreview = pm.getLeanbackLaunchIntentForPackage(ARCADE_PKG);
        if (installedPreview == null) installedPreview = pm.getLaunchIntentForPackage(ARCADE_PKG);

        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1A102B, 0xFF0A0E1B, 0xFF05070D});
        root.setBackground(bg);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(44), dp(38), dp(44), dp(38));
        card.setBackground(pillBg(0xD8111728, 0x33FFFFFF, dp(24)));

        TextView badge = makeText("TAHOE ARCADE  ·  SEGERA HADIR", 11, 0xFFA8FF1A, true);
        TextView title = makeText("Tahoe Arcade Segera Hadir", 32, 0xFFFFFFFF, true);
        title.setPadding(0, dp(8), 0, dp(12));
        TextView desc = makeText(
                "Pusat game interaktif Tahoe sedang disiapkan secara terpisah di repositori publik fk0u/tahoe-arcade "
                        + "agar hadir dengan pengalaman konsol 60 FPS yang benar-benar matang, sekaligus menjaga Tahoe TV tetap ringan dan stabil.",
                14, 0xFFCBD5E1, false);
        desc.setPadding(0, 0, 0, dp(24));

        card.addView(badge);
        card.addView(title);
        card.addView(desc);

        addBtn(card, "Kembali ke Tahoe TV", this::finish);
        if (installedPreview != null) {
            addBtn(card, "Buka Tahoe Arcade Preview (Terpasang)", () -> {
                try {
                    startActivity(installedPreview.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    finish();
                } catch (Exception ignored) {}
            });
        }

        root.addView(card, new FrameLayout.LayoutParams(dp(640), -2, Gravity.CENTER));
        setContentView(root);
        renderFocus();
    }

    private int dp(int v) { return v * dp1; }

    private void addBtn(LinearLayout parent, String label, Runnable action) {
        final int idx = buttons.size();
        TextView tv = makeText(label, 14, 0xFFFFFFFF, true);
        tv.setPadding(dp(22), dp(14), dp(22), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> { focusIdx = idx; renderFocus(); action.run(); });
        parent.addView(tv);
        buttons.add(tv);
    }

    private void renderFocus() {
        for (int i = 0; i < buttons.size(); i++) {
            TextView b = buttons.get(i);
            boolean focused = (i == focusIdx);
            b.setTextColor(focused ? 0xFF090D16 : 0xFFF8FAFC);
            b.setBackground(pillBg(
                    focused ? 0xFFFFFFFF : 0x1AFFFFFF,
                    focused ? 0xFFFFFFFF : 0x33FFFFFF,
                    dp(14)));
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event);
        int kc = event.getKeyCode();
        if (kc == KeyEvent.KEYCODE_BACK) { finish(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_UP) { focusIdx = Math.max(0, focusIdx - 1); renderFocus(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_DOWN) { focusIdx = Math.min(buttons.size() - 1, focusIdx + 1); renderFocus(); return true; }
        if (kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
            buttons.get(focusIdx).performClick();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private TextView makeText(String txt, int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(txt); tv.setTextSize(sp); tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable pillBg(int fill, int stroke, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(radiusPx); d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }
}
