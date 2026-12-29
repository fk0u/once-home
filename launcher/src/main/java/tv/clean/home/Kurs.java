package tv.clean.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;
import tech.kousozo.tahoetv.core.Discover;
import tech.kousozo.tahoetv.core.I18n;

/** Exchange rates to the rupiah, the Jakarta index and Bitcoin, from Google Finance through the ONCE server. */
final class Kurs extends FrameLayout implements Sheet {
    private static List<Discover.Quote> last; // shown at once the next time, then refreshed
    private static long lastAt;

    private final Home home;
    private final float S;
    private final String lang;
    private final LinearLayout list;
    private final Runnable again = new Runnable() { @Override public void run() { load(); postDelayed(this, 10 * 60_000L); } };

    Kurs(Home h) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage();
        setBackground(Tonton.sheetBg(h));
        setClickable(true); setFocusable(true); setFocusableInTouchMode(true);
        TextView title = tv(I18n.get(lang, "rate.title"), 46, 600, Ui.TEXT); title.setLetterSpacing(-0.02f);
        addAt(title, 112, 64); addAt(tv(I18n.get(lang, "rate.sub"), 19, 500, Ui.a(0x9E, Ui.TEXT)), 112, 128);
        addAt(tv(I18n.get(lang, "rate.credit"), 17, 500, Ui.a(0x80, Ui.TEXT)), 112, 1026);
        list = new LinearLayout(h); list.setOrientation(LinearLayout.VERTICAL);
        LayoutParams lp = new LayoutParams(px(1200), -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP); lp.topMargin = px(210); addView(list, lp);
        if (last != null) fill(last); else list.addView(tv(I18n.get(lang, "common.loading"), 28, 500, Ui.a(0xCC, Ui.TEXT)));
        post(this::requestFocus);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(again); post(again); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(again); super.onDetachedFromWindow(); }

    static List<Discover.Quote> last() { return last != null && System.currentTimeMillis() - lastAt < 24 * 3_600_000L ? last : null; }
    private static long asked;
    /** Asks for the rates when they are older than ten minutes; [done] runs only when new ones came. */
    static void look(Home h, Runnable done) {
        long now = System.currentTimeMillis();
        if (now - lastAt < 10 * 60_000L || now - asked < 60_000L) return;
        asked = now;
        Net.bg.execute(() -> {
            try { List<Discover.Quote> q = Discover.quotes(); if (!q.isEmpty()) h.ui.post(() -> { last = q; lastAt = System.currentTimeMillis(); done.run(); }); } catch (Exception ignored) { }
        });
    }

    private void load() {
        Net.bg.execute(() -> {
            List<Discover.Quote> got = null;
            try { got = Discover.quotes(); } catch (Exception ignored) {}
            final List<Discover.Quote> q = got;
            home.ui.post(() -> {
                if (q != null && !q.isEmpty()) { last = q; lastAt = System.currentTimeMillis(); fill(q); }
                else if (last == null || System.currentTimeMillis() - lastAt > 24 * 3_600_000L) { // yesterday's rates are not rates
                    last = null; list.removeAllViews(); list.addView(tv(I18n.get(lang, "watch.err"), 28, 600, Ui.a(0xCC, Ui.TEXT))); }
            });
        });
    }

    private void fill(List<Discover.Quote> quotes) {
        list.removeAllViews();
        for (Discover.Quote q : quotes) {
            LinearLayout r = new LinearLayout(home); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(px(36), px(24), px(36), px(24));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setCornerRadius(px(28)); g.setColor(Ui.w(0x12FFFFFF)); r.setBackground(g);
            r.addView(tv(tech.kousozo.tahoetv.core.Money.name(q.getId()), 30, 600, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(tv(tech.kousozo.tahoetv.core.Money.price(q, lang), 34, 700, Ui.TEXT));
            TextView p = tv(tech.kousozo.tahoetv.core.Money.percent(q, lang), 24, 600, q.getPercent() >= 0 ? 0xFF8BE0A4 : 0xFFFF9C8F); p.setGravity(Gravity.END);
            r.addView(p, new LinearLayout.LayoutParams(px(220), -2));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.bottomMargin = px(14); list.addView(r, rl);
        }
    }

    @Override public boolean key(KeyEvent e) { return e.getKeyCode() != KeyEvent.KEYCODE_BACK && e.getKeyCode() != KeyEvent.KEYCODE_MENU; }
    @Override public void onClose() {}

    private void addAt(TextView v, float x, float y) { LayoutParams lp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START); lp.setMarginStart(px(x)); lp.topMargin = px(y); addView(v, lp); }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int w, int color) { return Tonton.text(home, S, s, size, w, color); }
}
