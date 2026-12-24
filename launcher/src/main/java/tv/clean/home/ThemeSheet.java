package tv.clean.home;

import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.MyTheme;

/** "My themes": the ready-made ones and those made in the editor. The whole screen takes on the colours of the theme in
 *  focus, OK puts it on. The QR code opens the editor on any phone or laptop on this Wi-Fi. */
final class ThemeSheet extends FrameLayout implements Sheet {
    private final Home home;
    private final float S;
    private final String lang, on;
    private final ImageView back, front;
    private final TextView title;
    private View first;
    private MyTheme shown;

    ThemeSheet(Home h) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); on = Cfg.p(h).getString("my_theme", "");
        setClickable(true);
        back = wall(); front = wall();
        back.setImageDrawable(Tonton.sheetBg(h));
        View veil = new View(h); veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x59000000})); addView(veil, new LayoutParams(-1, -1));

        title = tv(I18n.get(lang, "theme.title"), 58, 700, Ui.TEXT); title.setLetterSpacing(-0.02f); addAt(title, 96, 70, 1200, -2);
        TextView sub = tv(I18n.get(lang, "theme.sub"), 24, 500, Ui.TEXT_2); addAt(sub, 96, 150, 1240, -2);

        LinearLayout body = new LinearLayout(h); body.setOrientation(LinearLayout.VERTICAL); body.setClipChildren(false); body.setClipToPadding(false);
        List<String> saved = Skin.saved(h);
        if (!on.isEmpty() && !saved.contains(on) && !template(on)) saved.add(0, on); // one that was tried without being saved
        if (!saved.isEmpty()) row(body, "theme.saved", saved);
        List<String> made = new ArrayList<>(); for (MyTheme t : MyTheme.getTEMPLATES()) made.add(t.css());
        row(body, "theme.templates", made);
        if (!on.isEmpty()) {
            TextView off = tv(I18n.get(lang, "theme.off"), 26, 600, Ui.TEXT); off.setGravity(Gravity.CENTER); off.setPadding(px(40), 0, px(40), 0);
            off.setFocusable(true); off.setFocusableInTouchMode(true); off.setClickable(true);
            off.setBackground(pill(false)); off.setOnFocusChangeListener((v, f) -> { off.setBackground(pill(f)); off.setTextColor(f ? Ui.w(0xFF141416) : Ui.TEXT); });
            off.setOnClickListener(v -> { Skin.off(home); home.closeSheet(); home.recreate(); });
            LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, px(76)); ol.topMargin = px(26); ol.setMarginStart(px(32)); body.addView(off, ol);
        }
        ScrollView sv = new ScrollView(h); sv.setVerticalScrollBarEnabled(false); sv.setClipToPadding(false); sv.setClipChildren(false); sv.setPadding(0, px(14), 0, px(60)); sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        addAt(sv, 64, 212, 1296, 868);

        LinearLayout make = new LinearLayout(h); make.setOrientation(LinearLayout.VERTICAL); make.setGravity(Gravity.CENTER_HORIZONTAL); make.setPadding(px(40), px(44), px(40), px(40));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(44)); g.setColor(0x33000000); g.setStroke(Math.max(1, px(1.5f)), Ui.w(0x33FFFFFF)); make.setBackground(g);
        TextView mt = tv(I18n.get(lang, "theme.make"), 34, 700, Ui.TEXT); wrap(mt, 2); make.addView(mt, new LinearLayout.LayoutParams(-1, -2));
        ImageView qr = new ImageView(h); GradientDrawable q = new GradientDrawable(); q.setCornerRadius(px(32)); q.setColor(tech.kousozo.tahoetv.core.Brand.SNOW); qr.setBackground(q); int p = px(22); qr.setPadding(p, p, p, p);
        qr.setContentDescription(I18n.get(lang, "theme.make"));
        if (h.companion != null) qr.setImageBitmap(ConnectSheets.Pair.qr(h.companion.themeUrl(), 512));
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(px(320), px(320)); ql.topMargin = px(30); make.addView(qr, ql);
        TextView ms = tv(I18n.get(lang, "theme.make_sub"), 23, 500, Ui.TEXT_2); wrap(ms, 5); ms.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2); ml.topMargin = px(28); make.addView(ms, ml);
        LayoutParams mk = new LayoutParams(px(440), -2, Gravity.END | Gravity.CENTER_VERTICAL); mk.setMarginEnd(px(72)); addView(make, mk);
        if (h.companion == null) make.setVisibility(GONE);
        post(() -> { if (first != null) first.requestFocus(); });
    }

    private static boolean template(String css) { for (MyTheme t : MyTheme.getTEMPLATES()) if (t.css().equals(css)) return true; return false; }

    private void row(LinearLayout body, String label, List<String> themes) {
        TextView l = tv(I18n.get(lang, label), 26, 700, Ui.TEXT); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2); ll.setMarginStart(px(32)); ll.topMargin = px(body.getChildCount() == 0 ? 0 : 22); body.addView(l, ll);
        LinearLayout line = null;
        for (int i = 0; i < themes.size(); i++) {
            if (i % 4 == 0) { line = new LinearLayout(home); line.setClipChildren(false); line.setClipToPadding(false); LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = px(i == 0 ? 14 : 6); rl.setMarginStart(px(20)); body.addView(line, rl); }
            line.addView(card(themes.get(i)), new LinearLayout.LayoutParams(px(308), -2));
        }
    }

    private View card(String css) {
        MyTheme t = MyTheme.parse(css).getTheme(); boolean sel = css.equals(on);
        LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(px(12), px(12), px(12), px(14));
        View pv = new View(home); pv.setBackground(new LookPreview(t)); c.addView(pv, new LinearLayout.LayoutParams(px(284), px(160)));
        TextView n = tv(t.getName().isEmpty() ? "CSS" : t.getName(), 25, 600, Ui.TEXT); n.setPadding(px(6), px(12), px(6), 0);
        if (sel) n.setText(Ui.iconText(n, R.drawable.ic_check, Ui.TEXT, n.getText().toString()));
        c.addView(n, new LinearLayout.LayoutParams(-1, -2));
        c.setContentDescription(n.getText() + ", " + I18n.get(lang, "theme.layout_" + ("material".equals(t.getLayout()) ? "flow" : "minimal".equals(t.getLayout()) ? "clean" : "dock")));
        c.setFocusable(true); c.setFocusableInTouchMode(true); c.setClickable(true);
        c.setOnFocusChangeListener((v, f) -> {
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(26)); g.setColor(Ui.w(0x33FFFFFF)); g.setStroke(px(4), Ui.highContrast(home) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : t.getFocus());
            v.setBackground(f ? g : null);
            v.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(Ui.dur(home, Ui.MED)).setInterpolator(Ui.out()).start();
            if (f) show(t);
        });
        c.setOnClickListener(v -> { if (css.equals(on)) { home.closeSheet(); return; } Skin.use(home, css); home.closeSheet(); home.recreate(); });
        if (first == null || sel) first = c;
        return c;
    }

    /** The screen turns into [t]'s own evening light. */
    private void show(MyTheme t) {
        if (t == shown) return;
        shown = t;
        Drawable was = front.getAlpha() > 0.5f && front.getDrawable() != null ? front.getDrawable() : back.getDrawable();
        front.animate().cancel(); back.setImageDrawable(was);
        BitmapDrawable d = new BitmapDrawable(getResources(), Skin.wall(t, 192, 108)); d.setFilterBitmap(true);
        front.setImageDrawable(d); front.setAlpha(0f);
        front.animate().alpha(1f).setDuration(Ui.dur(home, Ui.SLOW)).start();
        title.setTextColor(t.getText());
    }

    private ImageView wall() { ImageView v = new ImageView(home); v.setScaleType(ImageView.ScaleType.FIT_XY); addView(v, new LayoutParams(-1, -1)); return v; }
    private GradientDrawable pill(boolean f) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(38)); g.setColor(f ? Ui.w(0xFFFFFFFF) : Ui.w(0x26FFFFFF)); return g; }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        View f = findFocus();
        if (f == null) { if (first != null) first.requestFocus(); return true; }
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir != 0) { View n = f.focusSearch(dir); if (n != null) n.requestFocus(); return true; }
        if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) f.performClick();
        return true;
    }

    @Override public void onClose() {}

    private void addAt(View v, float x, float y, float w, float h) { LayoutParams lp = new LayoutParams(w < 0 ? -2 : px(w), h < 0 ? -2 : px(h), Gravity.TOP | Gravity.START); lp.setMarginStart(px(x)); lp.topMargin = px(y); addView(v, lp); }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int w, int color) { return Tonton.text(home, S, s, size, w, color); }
    private static void wrap(TextView t, int lines) { t.setSingleLine(false); t.setMaxLines(lines); t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE); t.setGravity(Gravity.CENTER_HORIZONTAL); }
}
