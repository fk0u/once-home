package tv.clean.home;

import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import tech.kousozo.tahoetv.core.I18n;

/** "Icons and banners": the choices on the left, this TV's own apps drawn in the focused one on the right. OK puts it on.
 *  Opened from an app's menu it is about that app alone. Only the focused choice is kept in memory. */
final class PackSheet extends FrameLayout implements Sheet {
    private static final int COLS = 3, ROWS = 3, ICONS = 6;

    private final Home h; private final Home.App one; private final float S; private final String lang;
    private final String[] values; // null: follow the TV (one app only)
    private final List<LinearLayout> rows = new ArrayList<>(); private final List<TextView[]> texts = new ArrayList<>();
    private final List<ImageView> banners = new ArrayList<>(), icons = new ArrayList<>(); private final List<Home.App> apps = new ArrayList<>();
    private final FrameLayout stage;
    private int sel, asked;

    PackSheet(Home h, Home.App one) {
        super(h);
        this.h = h; this.one = one; lang = TvViewer.get(h).getLanguage(); S = getResources().getDisplayMetrics().widthPixels / 1920f;
        values = one == null ? new String[]{"theme", "color", "dark", "light", "own"} : new String[]{null, "color", "dark", "light", "own"};
        setBackground(Look.page(h, 0xF2080A10)); setFocusable(true);
        LinearLayout left = new LinearLayout(h); left.setOrientation(LinearLayout.VERTICAL);
        TextView ti = tv(one == null ? t("tv.pack_title") : one.label, 56, 700, Ui.TEXT), sub = tv(t(one == null ? "tv.pack_sub" : "tv.pack_one_sub"), 26, 400, Ui.TEXT_2);
        sub.setSingleLine(false); sub.setMaxLines(3); sub.setLineSpacing(0, 1.2f); left.addView(ti);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = px(14); sl.bottomMargin = px(34); left.addView(sub, sl);
        String now = one == null ? Pack.choice(h, null) : Pack.mine(h, one.pkg);
        for (int i = 0; i < values.length; i++) {
            if (now != null && now.equals(values[i])) sel = i;
            final int n = i; LinearLayout row = new LinearLayout(h); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(px(30), 0, px(30), 0);
            LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL);
            String k = values[i] == null ? "follow" : values[i];
            TextView a = tv(t("own".equals(k) ? "tv.app_art_own" : "tv.pack_" + k), 30, 600, 0), b = tv(t("tv.pack_" + k + "_sub"), 23, 500, 0), tick = tv("✓", 32, 700, 0);
            col.addView(a); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.topMargin = px(5); col.addView(b, bl);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1)); row.addView(tick);
            row.setOnClickListener(v -> { sel = n; put(); });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, px(108)); rl.bottomMargin = px(14); left.addView(row, rl);
            rows.add(row); texts.add(new TextView[]{a, b, tick});
        }
        LayoutParams ll = new LayoutParams(px(640), -2, Gravity.CENTER_VERTICAL | Gravity.LEFT); ll.leftMargin = px(96); addView(left, ll);
        stage = new FrameLayout(h); GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ui.w(0x24FFFFFF), Ui.w(0x0FFFFFFF)}); g.setCornerRadius(px(44)); stage.setBackground(g);
        LayoutParams gl = new LayoutParams(px(1016), px(860), Gravity.CENTER_VERTICAL | Gravity.RIGHT); gl.rightMargin = px(84); addView(stage, gl);
        TextView note = tv(t("tv.pack_note"), 20, 400, Ui.TEXT_3); LayoutParams nl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); nl.leftMargin = px(96); nl.bottomMargin = px(34); addView(note, nl);
        if (one != null) { apps.add(one); banners.add(shot(148, 150, 720, 405, 34)); icons.add(shot(418, 600, 180, 180, 46)); }
        else {
            for (Home.App a : h.dock) apps.add(a);
            for (Home.App a : h.all) if (!apps.contains(a)) apps.add(a);
            while (apps.size() > COLS * ROWS) apps.remove(apps.size() - 1);
            for (int i = 0; i < apps.size(); i++) banners.add(shot(44 + (i % COLS) * 316, 44 + (i / COLS) * 192, 296, 166, 22));
            for (int i = 0; i < Math.min(ICONS, apps.size()); i++) icons.add(shot(44 + i * 158, 676, 138, 138, 36));
        }
        paint(); draw();
        post(this::requestFocus);
    }

    private ImageView shot(int x, int y, int w, int hgt, int r) {
        ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); Ui.clip(iv, px(r));
        LayoutParams lp = new LayoutParams(px(w), px(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = px(x); lp.topMargin = px(y); stage.addView(iv, lp);
        return iv;
    }

    /** The preview in the focused choice, drawn off the main thread; a later move makes this one stale. */
    private void draw() {
        final int ask = ++asked; final String v = values[sel] == null ? Pack.choice(h, null) : values[sel];
        Net.local.execute(() -> {
            PackageManager pm = h.getPackageManager(); List<Drawable> ban = new ArrayList<>(), sq = new ArrayList<>();
            for (int i = 0; i < apps.size(); i++) {
                if (ask != asked || h.isDestroyed()) return;
                Drawable b = null, q = null;
                try { b = Pack.preview(h, pm, apps.get(i), v, one != null ? 1.6f : 0.75f); if (i < icons.size()) q = Pack.previewIcon(h, pm, apps.get(i), v); } catch (RuntimeException | OutOfMemoryError ignored) { }
                ban.add(copy(b)); sq.add(copy(q));
            }
            h.ui.post(() -> {
                if (ask != asked) return;
                for (int i = 0; i < banners.size(); i++) banners.get(i).setImageDrawable(ban.get(i));
                for (int i = 0; i < icons.size(); i++) icons.get(i).setImageDrawable(sq.get(i));
                stage.setAlpha(0.55f); stage.animate().alpha(1f).setDuration(Ui.dur(h, 220)).setInterpolator(new DecelerateInterpolator()).start();
            });
        });
    }

    /** The same drawable may be on Home, with bounds of its own. */
    private Drawable copy(Drawable d) { return d == null || d.getConstantState() == null ? d : d.getConstantState().newDrawable(getResources()).mutate(); }

    private void paint() {
        String now = one == null ? Pack.choice(h, null) : Pack.mine(h, one.pkg);
        for (int i = 0; i < rows.size(); i++) {
            boolean f = i == sel, on = values[i] == null ? now == null : values[i].equals(now); TextView[] t = texts.get(i);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(30)); g.setColor(f ? Ui.w(0xFFFFFFFF) : Ui.w(0x14FFFFFF));
            if (f && Ui.highContrast(h)) g.setStroke(px(5), tech.kousozo.tahoetv.core.Brand.HC_FOCUS);
            rows.get(i).setBackground(g); t[0].setTextColor(f ? Ui.w(0xFF141416) : Ui.w(0xFFFFFFFF)); t[1].setTextColor(f ? Ui.w(0xCC141416) : Ui.w(0xB3FFFFFF)); t[2].setTextColor(f ? Ui.w(0xFF141416) : Ui.w(0xFFFFFFFF)); t[2].setVisibility(on ? VISIBLE : INVISIBLE);
        }
        setContentDescription(texts.get(sel)[0].getText() + ", " + texts.get(sel)[1].getText());
    }

    private void put() { Pack.choose(h, one == null ? null : one.pkg, values[sel]); paint(); draw(); h.loadApps(); }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        if (k == KeyEvent.KEYCODE_DPAD_UP && sel > 0) sel--;
        else if (k == KeyEvent.KEYCODE_DPAD_DOWN && sel < rows.size() - 1) sel++;
        else { if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) put(); return true; }
        paint(); draw();
        return true;
    }

    @Override public void onClose() { asked++; }

    private String t(String key) { return I18n.get(lang, key); }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int wght, int color) {
        TextView t = new TextView(h); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * S * Math.min(1.15f, Ui.textScale(h))); t.setTypeface(Ui.font(h, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); return t;
    }
}
