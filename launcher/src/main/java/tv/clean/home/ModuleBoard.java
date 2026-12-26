package tv.clean.home;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.Modules;

/** The viewer's own board: three cards to a row in the order they chose, and a last one that adds another. OK opens what a card is
 *  about, holding OK moves, changes or removes it. Every theme draws it in its own shapes ([Look]). */
final class ModuleBoard extends FrameLayout implements Sheet {
    private static final int COLS = 3, CW = 560, CH = 268, GAP = 24, LEFT = 96;
    private final Home h; private final float S; private final String lang; private final int look;
    private final ScrollView scroll; private final FrameLayout grid; private final TextView hint;
    private List<Modules.Item> items; private final List<Modul.Card> cards = new ArrayList<>(); private final List<FrameLayout> views = new ArrayList<>();
    private int sel; private String keep; // the card that was opened: found again after it moved
    private boolean down, held;
    private final Runnable hold = () -> { if (down && sel < items.size()) { held = true; more(); } };
    private final Runnable minute = new Runnable() { @Override public void run() { Modul.ask(h); fill(); postDelayed(this, 60_000L); } };

    ModuleBoard(Home h) {
        super(h);
        this.h = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); look = Look.of(h);
        setBackground(Look.page(h)); setClickable(true); setFocusable(true); setFocusableInTouchMode(true);
        TextView t = tv(I18n.get(lang, "mod.title"), 50, 600, Ui.TEXT); t.setLetterSpacing(-0.02f); at(this, t, LEFT, 64, 1200, -2);
        at(this, tv(I18n.get(lang, "mod.sub"), 23, 500, Ui.a(0xB8, Ui.TEXT)), LEFT, 132, 1500, -2);
        grid = new FrameLayout(h); grid.setClipChildren(false); grid.setClipToPadding(false); grid.setPadding(0, px(24), 0, px(40));
        scroll = new ScrollView(h); scroll.setVerticalScrollBarEnabled(false); scroll.setFocusable(false); scroll.setClipToPadding(false); scroll.addView(grid, new LayoutParams(-1, -2));
        LayoutParams sl = new LayoutParams(-1, -1); sl.topMargin = px(176); sl.bottomMargin = px(84); addView(scroll, sl);
        hint = tv(I18n.get(lang, "mod.hint"), 21, 500, Ui.a(0xB8, Ui.TEXT)); hint.setGravity(Gravity.CENTER);
        LayoutParams hl = new LayoutParams(-1, -2, Gravity.BOTTOM); hl.bottomMargin = px(34); addView(hint, hl);
        fill();
        post(this::requestFocus);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(minute); post(minute); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(minute); removeCallbacks(hold); super.onDetachedFromWindow(); }
    @Override public void onBack() { requestFocus(); fill(); }
    @Override public void onClose() {}

    // ------------------------------------------------------------------ drawing

    void fill() {
        items = Modul.shown(h); cards.clear(); views.clear(); grid.removeAllViews();
        if (keep != null) { for (int i = 0; i < items.size(); i++) if (items.get(i).getId().equals(keep)) sel = i; keep = null; }
        for (Modules.Item i : items) cards.add(Modul.card(h, i));
        boolean more = !h.kids() && !h.guest(); // only the family changes the board
        int n = items.size() + (more ? 1 : 0);
        for (int i = 0; i < n; i++) {
            FrameLayout f = i < items.size() ? card(cards.get(i)) : plus(); final int at = i;
            f.setOnClickListener(v -> { sel = at; paint(); open(); });
            f.setOnLongClickListener(v -> { sel = at; paint(); if (at < items.size()) more(); return true; });
            at(grid, f, LEFT + i % COLS * (CW + GAP), i / COLS * (CH + GAP), CW, CH); views.add(f);
        }
        sel = Math.max(0, Math.min(sel, n - 1));
        paint();
    }

    private FrameLayout card(Modul.Card c) {
        FrameLayout f = new FrameLayout(h); f.setPadding(px(30), px(26), px(30), px(22));
        LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL); f.addView(col, new LayoutParams(-1, -1));
        LinearLayout top = new LinearLayout(h); top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView g = Ui.icon(h, c.icon, 0, Ui.TEXT); g.setTag("g"); top.addView(g, new LinearLayout.LayoutParams(px(28), px(28)));
        TextView head = tv(c.head, 21, 600, Ui.TEXT); head.setTag("2"); LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, -2, 1); hl.setMarginStart(px(12)); top.addView(head, hl);
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));
        if (!c.big.isEmpty()) {
            int len = c.big.length(); TextView b = tv(c.big, len <= 5 ? 72 : len <= 14 ? 46 : 33, len <= 5 ? 500 : 600, Ui.TEXT); b.setLetterSpacing(-0.02f);
            if (len > 24) lines(b, 2);
            col.addView(b, gap(len <= 5 ? 8 : 18));
        }
        if (!c.sub.isEmpty()) { TextView s = tv(c.sub, 23, 500, Ui.TEXT); s.setTag("2"); col.addView(s, gap(8)); }
        int room = c.big.isEmpty() ? 3 : 2;
        for (int i = 0; i < Math.min(room, c.lines.size()); i++) {
            TextView l = tv(c.lines.get(i), c.big.isEmpty() ? 23 : 21, 500, Ui.TEXT); if (c.big.isEmpty()) lines(l, c.lines.size() == 1 ? 5 : c.lines.size() == 2 ? 2 : 1); else l.setTag("2");
            col.addView(l, gap(c.big.isEmpty() ? 14 : 8));
        }
        StringBuilder all = new StringBuilder(c.head); for (String x : new String[]{c.big, c.sub}) if (!x.isEmpty()) all.append(", ").append(x); for (String x : c.lines) all.append(", ").append(x);
        f.setContentDescription(all);
        return f;
    }

    private FrameLayout plus() {
        FrameLayout f = new FrameLayout(h); LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER);
        ImageView g = Ui.icon(h, R.drawable.ic_plus, 0, Ui.TEXT); g.setTag("g"); col.addView(g, new LinearLayout.LayoutParams(px(52), px(52)));
        String s = I18n.get(lang, "mod.add"); TextView t = tv(s, 25, 600, Ui.TEXT); col.addView(t, gap(14)); f.addView(col, new LayoutParams(-1, -1)); f.setContentDescription(s);
        return f;
    }

    private void paint() {
        for (int i = 0; i < views.size(); i++) {
            FrameLayout f = views.get(i); boolean on = i == sel;
            if (!(f.getBackground() instanceof Look.Face)) f.setBackground(Look.face(h, px(look == Look.FLOW ? 44 : 34)).base(Ui.w(0x1FFFFFFF)));
            ((Look.Face) f.getBackground()).set(on, false);
            Look.repaint(f, Look.ink(h, on, false), Look.ink2(h, on, false));
            f.animate().scaleX(on && look != Look.CLASSIC ? 1.03f : 1f).scaleY(on && look != Look.CLASSIC ? 1.03f : 1f).setDuration(Ui.dur(h, 140)).start();
        }
        if (views.isEmpty()) return;
        setContentDescription(views.get(sel).getContentDescription());
        final int y = sel / COLS * px(CH + GAP); scroll.post(() -> { int s = scroll.getScrollY(), room = scroll.getHeight() - px(CH + 60); if (y < s) scroll.smoothScrollTo(0, y); else if (y > s + room) scroll.smoothScrollTo(0, y - room); });
    }

    // ------------------------------------------------------------------ keys

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER;
        if (ok) { // decided when it is let go: held for a moment it is the card's menu
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) { down = true; held = false; postDelayed(hold, ViewConfiguration.getLongPressTimeout()); }
            else if (e.getAction() == KeyEvent.ACTION_DOWN && e.isLongPress() && down && !held) { removeCallbacks(hold); hold.run(); }
            else if (e.getAction() == KeyEvent.ACTION_UP) { removeCallbacks(hold); if (down && !held) open(); down = false; }
            return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int n = views.size(), was = sel;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && sel % COLS > 0) sel--;
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && sel % COLS < COLS - 1 && sel < n - 1) sel++;
        else if (k == KeyEvent.KEYCODE_DPAD_UP && sel >= COLS) sel -= COLS;
        else if (k == KeyEvent.KEYCODE_DPAD_DOWN && sel / COLS < (n - 1) / COLS) sel = Math.min(n - 1, sel + COLS);
        if (sel != was) paint();
        return true;
    }

    private void open() {
        if (sel < items.size()) { Runnable r = cards.get(sel).open; if (r != null) r.run(); else if (!h.kids() && !h.guest()) more(); return; }
        if (Modul.addable(h).isEmpty()) h.toast(I18n.get(lang, "mod.full")); else h.openSheet(new ModulSheets.Add(h));
    }

    private void more() {
        if (h.kids() || h.guest()) return;
        removeCallbacks(hold); down = false; keep = items.get(sel).getId();
        h.openSheet(new ModulSheets.Menu(h, items.get(sel), cards.get(sel).open));
    }

    // ------------------------------------------------------------------ helpers

    private int px(float v) { return Math.round(v * S); }
    private LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.topMargin = px(top); return l; }
    private static void lines(TextView t, int n) { t.setSingleLine(n == 1); t.setMaxLines(n); t.setEllipsize(TextUtils.TruncateAt.END); }
    private void at(FrameLayout in, View v, float x, float y, float w, float hgt) { LayoutParams lp = new LayoutParams(px(w), hgt < 0 ? -2 : px(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = px(x); lp.topMargin = px(y); in.addView(v, lp); }
    private TextView tv(String s, float size, int w, int color) { TextView t = Tonton.text(h, S, s, size, w, color); lines(t, 1); return t; }
}
