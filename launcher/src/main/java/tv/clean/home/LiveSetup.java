package tv.clean.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** First time ONCE Live opens: pick a look (Modern, Grid, Classic TV) from three sketches, and whether the guide plays
 *  a quiet preview. One OK on a card chooses and starts watching; "Skip" keeps Modern. Shown once; Settings changes it later. */
public class LiveSetup extends Activity {
    static boolean needed(Context c) {
        return !c.getSharedPreferences("live", MODE_PRIVATE).getBoolean("setup_done", false);
    }
    static void markDone(Context c) {
        c.getSharedPreferences("live", MODE_PRIVATE).edit().putBoolean("setup_done", true).apply();
    }

    float S = 1f;
    int px(float v) { return Math.round(v * S); }
    String lang;

    TextView tv(String s, float size, int w, int color) {
        TextView t = new TextView(this);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * S * Ui.pageScale(this) * (size >= 40 ? 1.08f : 1.15f));
        t.setTypeface(Ui.font(this, w)); t.setTextColor(color); t.setIncludeFontPadding(false); t.setText(s);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (TvGuard.blockIfNotTv(this)) return;
        S = getResources().getDisplayMetrics().widthPixels / 1920f;
        lang = TvViewer.get(this).getLanguage();
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Ui.DEEP);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(px(120), px(90), px(120), px(60));
        TextView h = tv(I18n.get(lang, "tv.live_setup_title"), 64, 700, Ui.TEXT); h.setGravity(Gravity.CENTER);
        page.addView(h);
        TextView s = tv(I18n.get(lang, "tv.live_setup_sub"), 24, 400, Ui.a(0xCC, Ui.SOFT)); s.setGravity(Gravity.CENTER); s.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(px(1200), -2); sl.topMargin = px(20); page.addView(s, sl);
        LinearLayout cards = new LinearLayout(this); cards.setClipChildren(false); page.setClipChildren(false);
        String cur = Live.layout(this);
        View focus = null;
        for (int i = 0; i < Live.LAYOUTS.length; i++) {
            String id = Live.LAYOUTS[i];
            View c = card(this, S, id, I18n.get(lang, "tv.live_layout_" + id), I18n.get(lang, "tv.live_layout_" + id + "_sub"), id.equals(cur), () -> {
                getSharedPreferences("live", MODE_PRIVATE).edit().putString("live_layout", id).putBoolean("setup_done", true).apply();
                start();
            });
            if (id.equals(cur)) focus = c;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(520), -2); if (i > 0) lp.leftMargin = px(32);
            cards.addView(c, lp);
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.topMargin = px(56); page.addView(cards, cl);
        LinearLayout btns = new LinearLayout(this); btns.setGravity(Gravity.CENTER);
        boolean[] prev = {LivePreview.enabled(this)};
        TextView pv = pill("", false, null);
        Runnable label = () -> pv.setText(I18n.get(lang, "tv.live_preview") + (prev[0] ? "  ●" : "  ○"));
        label.run();
        pv.setOnClickListener(v -> { prev[0] = !prev[0]; Cfg.p(this).edit().putBoolean("live_preview", prev[0]).apply(); label.run(); });
        btns.addView(pv);
        TextView skip = pill(I18n.get(lang, "tv.live_setup_skip"), false, () -> { markDone(this); start(); });
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2); kl.leftMargin = px(24); btns.addView(skip, kl);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.topMargin = px(48); page.addView(btns, bl);
        TextView hint = tv(I18n.get(lang, "tv.live_setup_hint"), 19, 500, Ui.a(0x99, Ui.SOFT)); hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2); hl.topMargin = px(28); page.addView(hint, hl);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        Ui.direction(root);
        setContentView(root);
        if (focus != null) { View f = focus; f.post(f::requestFocus); }
    }

    @Override public void onBackPressed() { markDone(this); start(); } // back = skip, never a dead end

    void start() { startActivity(new Intent(this, Live.class)); finish(); }

    TextView pill(String text, boolean primary, Runnable run) {
        TextView b = tv(text, 24, 600, Ui.TEXT);
        b.setPadding(px(36), px(22), px(36), px(22)); b.setFocusable(true); b.setClickable(true);
        b.setBackground(bg(0x24FFFFFF, Ui.R_BTN, false));
        b.setOnFocusChangeListener((v, f) -> b.setBackground(bg(f ? 0x47FFFFFF : 0x24FFFFFF, Ui.R_BTN, f)));
        if (run != null) b.setOnClickListener(v -> run.run());
        return b;
    }

    GradientDrawable bg(int fill, float r, boolean ring) { return bg(S, fill, r, ring); }
    static GradientDrawable bg(float S, int fill, float r, boolean ring) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(Math.round(r * S));
        if (ring) g.setStroke(Math.max(2, Math.round(5 * S)), Ui.ACCENT);
        return g;
    }

    /** A look card: the sketch on top, its name and one line under it. Shared with onboarding. */
    static LinearLayout card(Activity a, float S, String id, String name, String sub, boolean selected, Runnable onPick) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * S);
        c.setPadding(pad, pad, pad, Math.round(22 * S));
        ImageView img = new ImageView(a); img.setImageDrawable(new LookPreview(id)); img.setScaleType(ImageView.ScaleType.FIT_XY);
        c.addView(img, new LinearLayout.LayoutParams(-1, -2));
        img.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { int hh = (r - l) * 9 / 16; if (v.getLayoutParams().height != hh) { v.getLayoutParams().height = hh; v.post(v::requestLayout); } });
        TextView n = new TextView(a); n.setText(selected ? name + "  ✓" : name);
        n.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 30 * S * Ui.pageScale(a) * 1.15f); n.setTypeface(Ui.font(a, 700)); n.setTextColor(Ui.TEXT);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2); nl.topMargin = Math.round(16 * S); c.addView(n, nl);
        TextView d = new TextView(a); d.setText(sub); d.setSingleLine(false); d.setMaxLines(2);
        d.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 19 * S * Ui.pageScale(a) * 1.15f); d.setTypeface(Ui.font(a, 400)); d.setTextColor(Ui.a(0xCC, Ui.SOFT));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2); dl.topMargin = Math.round(6 * S); c.addView(d, dl);
        int base = selected ? Ui.a(0x33, Ui.ACCENT) : 0x14FFFFFF;
        c.setBackground(bg(S, base, Ui.R_CARD, false));
        c.setFocusable(true); c.setClickable(true); c.setTag(selected);
        c.setOnFocusChangeListener((v, f) -> {
            c.setBackground(bg(S, f ? 0x33FFFFFF : base, Ui.R_CARD, f));
            if (!Cfg.lite(a)) c.animate().scaleX(f ? 1.03f : 1f).scaleY(f ? 1.03f : 1f).setDuration(Ui.fade(a, 150)).start();
        });
        c.setOnClickListener(v -> onPick.run());
        return c;
    }
}
