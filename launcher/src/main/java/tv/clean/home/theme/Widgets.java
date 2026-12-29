package tv.clean.home.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Desktop widgets beside the Home screen: the viewer's modules (weather, calendar, prayer, news, a countdown…) in their
 *  order, as many as fit. Every theme that offers Part.WIDGETS gets them in its own skin
 *  (Mac: solid macOS colours, tvOS: liquid glass, Material: tonal M3, Compact: One UI cards).
 *  The side and the size are shared options (prefs "w_*"), set in Settings. */
public final class Widgets implements Component {
    /** The look of one theme's widget cards. */
    static final class Skin {
        final int weather, calendar, prayer, media, calText, calSub, calHead, prayerHead, stroke;
        final float radius;
        Skin(int weather, int calendar, int calHead, int calText, int calSub, int prayer, int prayerHead, int media, float radius, int stroke) {
            this.weather = weather; this.calendar = calendar; this.calHead = calHead; this.calText = calText; this.calSub = calSub;
            this.prayer = prayer; this.prayerHead = prayerHead; this.media = media; this.radius = radius; this.stroke = stroke;
        }
    }

    static Skin skin(String theme, String variant) {
        switch (theme + "/" + variant) { // the Figma variations: Material teal / monochrome / high contrast
            case "tvos/day": return new Skin(0x8C2B3E63, 0x8C2B3E63, 0xFFFF8A80, 0xFFFFFFFF, 0xCCFFFFFF, 0x8C2B3E63, 0xFF8EE3A8, 0x8C2B3E63, 26, 0x40FFFFFF); // daylight: blue-tinted glass
            case "tvos/night": return new Skin(0xB30B0B12, 0xB30B0B12, 0xFFFF8A80, 0xFFFFFFFF, 0xB3FFFFFF, 0xB30B0B12, 0xFF8EE3A8, 0xB30B0B12, 26, 0x1FFFFFFF); // night: deeper glass
            case "compact/light": case "compact/colourful": return new Skin(0xFF3E7BD6, 0xFFFFFFFF, 0xFF3E91FF, 0xFF111318, 0xFF5B6170, 0xFF2F7D57, 0xFFDDF7E8, 0xFF5B4FC8, 22, 0x14000000); // One UI light cards
            case "compact/dark": return new Skin(0xFF1F4E8C, 0xFF1C1F26, 0xFF3E91FF, 0xFFF2F4F8, 0xFFA0A6B2, 0xFF1C1F26, 0xFF4CD08A, 0xFF242833, 22, 0);
            case "mac/night": return new Skin(0xFF1D3A5F, 0xFF2C2C2E, 0xFFFF6961, 0xFFF2F2F7, 0xFFAEAEB2, 0xFF2C2C2E, 0xFF8EE3A8, 0xFF3A2152, 20, 0);
        }
        return skin(theme);
    }

    static Skin skin(String theme) {
        switch (theme) {
            case "minimal": return new Skin(0x59101014, 0x59101014, 0xD9FFFFFF, 0xFFFFFFFF, 0xCCFFFFFF, 0x59101014, 0xD9FFFFFF, 0x59101014, 22, 0); // Clean: the same quiet shade as its match line
            case "tvos": return new Skin(0x8C17171A, 0x8C17171A, 0xFFFF8A80, 0xFFFFFFFF, 0xCCFFFFFF, 0x8C17171A, 0xFF8EE3A8, 0x8C17171A, 26, 0x33FFFFFF);
            // Material 3 Expressive: vivid containers, a light "fixed" calendar card, mixed shapes (see radii)
            case "material": return new Skin(0xFF6B3FB8, 0xFFE4C6FF, 0xFF5B2DA0, 0xFF2A1445, 0xFF4A2470, 0xFF3F2F48, 0xFFF6B4A0, 0xFF8E3A6E, 32, 0); // Material Flow: violet, lilac, plum, peach
            case "compact": return new Skin(0xFF1F4E8C, 0xFF1E1E22, 0xFF3E91FF, 0xFFFFFFFF, 0xFFA0A0A8, 0xFF1E1E22, 0xFF4CD08A, 0xFF2A2A30, 22, 0);
            default: return new Skin(0xFF2F6FB8, 0xFFF2F2F7, 0xFFE5484D, 0xFF1C1C1E, 0xFF6E6E73, 0xFF3A3A3C, 0xFF8EE3A8, 0xFF5B2A86, 20, 0); // mac
        }
    }

    final String theme;
    LinearLayout col;
    Skin s;
    float scale = 1f;

    public Widgets(String theme) { this.theme = theme; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cfg", Context.MODE_PRIVATE); }
    public static String side(Context c) { return prefs(c).getString("w_side", "right"); }
    public static String size(Context c) { return prefs(c).getString("w_size", "m"); }

    @Override public Part part() { return Part.WIDGETS; }

    @Override public void attach(Host h) {
        s = skin(theme, Variant.of(h.ctx(), theme));
        String sz = size(h.ctx());
        scale = "s".equals(sz) ? 0.85f : "l".equals(sz) ? 1.15f : 1f;
        col = new LinearLayout(h.ctx()); col.setOrientation(LinearLayout.VERTICAL);
        boolean left = "left".equals(side(h.ctx()));
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams((int) h.px(("minimal".equals(theme) ? 190 : 230) * scale), -2, /* Clean: clear of the clock in the middle */ (left ? Gravity.START : Gravity.END) | Gravity.TOP);
        l.topMargin = (int) h.px("mac".equals(theme) ? 110 : 96); // the other looks have a taller dock
        if (left) l.leftMargin = h.margin(); else l.rightMargin = h.margin();
        h.layer().addView(col, l);
    }

    @Override public void update(Host h) {
        if (col == null) return;
        col.removeAllViews();
        int thin = "material".equals(theme) ? 800 : 300, n = 0;
        for (String[] m : h.modules()) {
            String type = m[0], big = m[2];
            if ("calendar".equals(type) && "minimal".equals(theme)) continue; // the date is already under Clean's clock
            boolean day = "calendar".equals(type), sky = "weather".equals(type), song = "media".equals(type);
            LinearLayout k = card(h, sky ? s.weather : day ? s.calendar : song ? s.media : s.prayer, n++);
            int head = day ? s.calHead : sky || song ? 0xD9FFFFFF : s.prayerHead, text = day ? s.calText : 0xFFFFFFFF, sub = day ? s.calSub : 0xD9FFFFFF;
            one(add(k, lab(h, 12, 700, head), song ? "♪  " + m[1] : day ? m[1].toUpperCase(Locale.forLanguageTag(h.lang())) : m[1]));
            if (!big.isEmpty()) { TextView t = add(k, lab(h, big.length() <= 5 ? 40 : 15, big.length() <= 5 ? day && "mac".equals(theme) ? 400 : thin : 700, text), big); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); }
            if (!m[3].isEmpty()) one(add(k, lab(h, 12, 500, sub), m[3]));
            boolean words = big.isEmpty();
            for (int i = 4; i < Math.min(m.length, words ? 6 : 5); i++) { TextView t = add(k, lab(h, 12, 500, words ? text : sub), m[i]); t.setMaxLines(words ? 2 : 1); t.setEllipsize(TextUtils.TruncateAt.END); }
        }
        fit(h);
    }

    private static void one(TextView t) { t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); }

    /** The first ones that fit above the dock; the board has them all. */
    private void fit(Host h) {
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) col.getLayoutParams(); int room = h.floor() - l.topMargin;
        while (col.getChildCount() > 1) {
            col.measure(View.MeasureSpec.makeMeasureSpec(l.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (col.getMeasuredHeight() <= room) return;
            col.removeViewAt(col.getChildCount() - 1);
        }
    }

    @Override public void show(boolean v) { if (col != null) col.setVisibility(v ? View.VISIBLE : View.GONE); }

    @Override public void detach(Host h) { if (col != null) h.layer().removeView(col); col = null; }

    TextView lab(Host h, float sp, int weight, int color) { return h.label(sp * scale, weight, color); }

    static TextView add(LinearLayout parent, TextView t, String s) { t.setText(s); parent.addView(t); return t; }

    /** M3 Expressive mixes shapes: a cut corner, a soft squircle, a pill and a leaf; the other skins use one radius. */
    float[] radii(Host h, int i) {
        float big = h.px(40 * scale), small = h.px(10 * scale), pill = h.px(60 * scale), mid = h.px(s.radius * scale);
        if (!"material".equals(theme)) return new float[]{mid, mid, mid, mid, mid, mid, mid, mid};
        switch (i % 4) {
            case 0: return new float[]{big, big, big, big, big, big, small, small};   // weather: one sharp corner
            case 1: return new float[]{big, big, big, big, big, big, big, big};       // calendar: soft squircle
            case 2: return new float[]{pill, pill, pill, pill, pill, pill, pill, pill}; // prayer: pill
            default: return new float[]{big, big, small, small, big, big, small, small}; // media: leaf
        }
    }

    LinearLayout card(Host h, int color, int index) {
        LinearLayout c = new LinearLayout(h.ctx()); c.setOrientation(LinearLayout.VERTICAL);
        int px = (int) h.px(("material".equals(theme) ? 22 : 16) * scale), py = (int) h.px(12 * scale);
        c.setPadding(px, py, px, py);
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadii(radii(h, index));
        if (s.stroke != 0) g.setStroke((int) h.px(1), s.stroke);
        c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = (int) h.px(12 * scale);
        col.addView(c, lp);
        return c;
    }
}
