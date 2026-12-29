package tv.clean.home;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import tech.kousozo.tahoetv.core.LocalTv;

/** "On now" shelf above the dock while Live TV is focused: a row of channel cards, light Views only, not focusable
 *  (the dock stays the single focus system). Fades in and out with the hero preview. */
final class LiveStrip extends LinearLayout {
    private boolean shown;

    LiveStrip(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
        setAlpha(0f);
        setVisibility(GONE);
        setClipChildren(false);
    }

    /** Card size and look the current cards were built for. */
    private String builtSize = "";

    private List<tech.kousozo.tahoetv.core.Football.Match> matches = new java.util.ArrayList<>(); private String matchSign = ""; private Home home;
    /** Football first: these matches come before the channels at the next show(). */
    void lead(Home h, List<tech.kousozo.tahoetv.core.Football.Match> l) { home = h; matches = l; matchSign = Bola.sign(h, l); }

    /** Shows up to [max] cards; rebuilds when the list, the card size or the look changed. */
    /** The channel on card [i] as drawn: Live.cached may have been reloaded in another order since. */
    @SuppressWarnings("unchecked") LocalTv.Entry shown(int i) {
        List<LocalTv.Entry> l = (List<LocalTv.Entry>) getTag();
        return l == null || i < 0 || i >= l.size() ? null : l.get(i);
    }

    void show(List<LocalTv.Entry> entries, int max, float cardW, float cardH, float gap) {
        if (entries == null || entries.isEmpty()) { hide(); return; }
        String size = max + "x" + (int) cardW + "x" + (int) cardH + "x" + (int) gap + (Cfg.plain(getContext()) ? "c" : "") + matchSign;
        // rebuilt for new channels and for new card sizes: after a look change the first pass may come from another layout
        if (getChildCount() == 0 || getTag() != entries || !size.equals(builtSize)) {
            removeAllViews();
            setTag(entries); builtSize = size;
            focusFor = null; focusIdx = Integer.MIN_VALUE; // new cards: setFocusIndex paints them all once
            Context c = getContext();
            int lead = Math.min(matches.size(), max);
            for (int i = 0; i < lead; i++) {
                LayoutParams ml = new LayoutParams((int) cardW, (int) cardH); if (i > 0) ml.setMarginStart((int) gap);
                addView(Bola.card(home, matches.get(i), 1f, cardW, cardH, Ui.dp(c, 16)), ml);
            }
            for (int i = lead; i < Math.min(max, entries.size() + lead); i++) {
                LocalTv.Entry e = entries.get(i - lead);
                FrameLayout card = new FrameLayout(c);
                card.setBackground(new GlassDrawable(Ui.dp(c, 16), Ui.GLASS, Ui.dp(c, 1)));
                TextView fb = Ui.text(c, 18, 700, Ui.TEXT_2); fb.setShadowLayer(0, 0, 0, 0); fb.setGravity(Gravity.CENTER);
                card.addView(fb, new FrameLayout.LayoutParams(-1, -1));
                ImageView logo = new ImageView(c); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-1, -1);
                ll.setMargins((int) Ui.dp(c, 14), (int) Ui.dp(c, 10), (int) Ui.dp(c, 14), (int) Ui.dp(c, 30));
                card.addView(logo, ll);
                Ui.bindLogo(e.getChannel().getLogo(), logo, fb, e.getName());
                TextView name = Ui.text(c, 12, 600, Ui.TEXT); name.setGravity(Gravity.CENTER);
                name.setText(e.getName()); name.setShadowLayer(0, 0, 0, 0);
                card.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
                name.setPadding(8, 0, 8, (int) Ui.dp(c, 8));
                if (Cfg.plain(c)) { // Classic 2013: slate poster cards standing on a mirror floor
                    card.setBackground(Ui.solidRound(0xFF2A2D33, Ui.dp(c, 4)));
                    LinearLayout col = new LinearLayout(c); col.setOrientation(VERTICAL); col.setClipChildren(false);
                    col.addView(card, new LayoutParams((int) cardW, (int) cardH));
                    FrameLayout mirror = new FrameLayout(c);
                    ImageView rl = new ImageView(c); rl.setScaleType(ImageView.ScaleType.FIT_CENTER); TextView rf = Ui.text(c, 18, 700, Ui.TEXT_2); rf.setGravity(Gravity.CENTER);
                    mirror.setBackground(Ui.solidRound(0xFF2A2D33, Ui.dp(c, 4)));
                    mirror.addView(rf, new FrameLayout.LayoutParams(-1, -1)); mirror.addView(rl, ll);
                    Ui.bindLogo(e.getChannel().getLogo(), rl, rf, e.getName());
                    mirror.setScaleY(-1f); mirror.setAlpha(0.28f);
                    View fade = new View(c); fade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00141518, 0xFF141518}));
                    FrameLayout reflect = new FrameLayout(c);
                    reflect.addView(mirror, new FrameLayout.LayoutParams((int) cardW, (int) cardH));
                    reflect.addView(fade, new FrameLayout.LayoutParams((int) cardW, (int) (cardH * 0.2f)));
                    LayoutParams rp = new LayoutParams((int) cardW, (int) (cardH * 0.2f)); rp.topMargin = (int) Ui.dp(c, 3);
                    reflect.setClipBounds(new android.graphics.Rect(0, 0, (int) cardW, (int) (cardH * 0.2f))); col.addView(reflect, rp);
                    LayoutParams lp = new LayoutParams((int) cardW, -2);
                    if (i > 0) lp.setMarginStart((int) gap);
                    addView(col, lp);
                    continue;
                }
                LayoutParams lp = new LayoutParams((int) cardW, (int) cardH);
                if (i > 0) lp.setMarginStart((int) gap);
                addView(card, lp);
            }
        }
        if (shown) return;
        shown = true;
        setVisibility(VISIBLE);
        animate().cancel();
        setTranslationY(Ui.dp(getContext(), 12));
        animate().alpha(1f).translationY(0).setDuration(Ui.dur(getContext(), Ui.MED)).setInterpolator(Ui.out()).start();
    }

    /** Rings the focused card ([idx] < 0 = none) and lifts it a little. */
    private int focusIdx = Integer.MIN_VALUE; private Object focusFor;
    /** Only the card that lost focus and the one that gained it change; each card keeps its two backgrounds, built once. */
    void setFocusIndex(int idx, int ms) {
        if (getTag() != focusFor) { focusFor = getTag(); focusIdx = Integer.MIN_VALUE; } // new cards: paint them all once
        if (idx == focusIdx) return;
        for (int i = 0; i < getChildCount(); i++) {
            if (focusIdx != Integer.MIN_VALUE && i != idx && i != focusIdx) continue;
            android.view.View v = getChildAt(i);
            if (v instanceof LinearLayout) v = ((LinearLayout) v).getChildAt(0); // Classic: the card above its reflection
            boolean f = i == idx;
            v.setBackground(bg(v, f));
            v.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(ms).start();
        }
        focusIdx = idx;
    }

    /** Per card: [glass, ring, high-contrast flag the ring was built with]. The glass is the one show() set. */
    private android.graphics.drawable.Drawable bg(android.view.View v, boolean focused) {
        Context c = getContext();
        boolean hc = Ui.highContrast(c);
        Object t = v.getTag(R.id.strip_bg);
        Object[] d;
        if (t instanceof Object[]) d = (Object[]) t;
        else {
            android.graphics.drawable.Drawable glass = v.getBackground() != null ? v.getBackground() : new GlassDrawable(Ui.dp(c, 16), Ui.GLASS, Ui.dp(c, 1)); // the card's own surface
            d = new Object[]{glass, null, hc};
            v.setTag(R.id.strip_bg, d);
        }
        if (!focused) return (android.graphics.drawable.Drawable) d[0];
        if (d[1] == null || (Boolean) d[2] != hc) { d[1] = Ui.focusRing(c, Ui.dp(c, 16)); d[2] = hc; } // high contrast toggled: new ring colours
        return (android.graphics.drawable.Drawable) d[1];
    }

    void hide() {
        if (!shown) return;
        shown = false;
        animate().cancel();
        animate().alpha(0f).setDuration(Ui.dur(getContext(), Ui.FAST)).withEndAction(() -> { if (!shown) setVisibility(GONE); }).start();
    }
}
