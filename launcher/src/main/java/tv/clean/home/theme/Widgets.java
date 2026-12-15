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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Desktop widgets beside the Home screen: weather (with today's high/low), a calendar day, the next
 *  prayer, and phone now-playing. Every theme that offers Part.WIDGETS gets them in its own skin
 *  (Mac: solid macOS colours, tvOS: liquid glass, Material: tonal M3, Compact: One UI cards).
 *  Which widgets show, the side and the size are shared options (prefs "w_*"), set in Settings. */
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
            case "material/teal": return new Skin(0xFF00594F, 0xFFD2F2EC, 0xFF00594F, 0xFF00201C, 0xFF2D4F49, 0xFF27486B, 0xFFCDE3FF, 0xFF3F4F4C, 32, 0);
            case "material/mono": return new Skin(0xFF3A3A3A, 0xFFE4E4E4, 0xFF3A3A3A, 0xFF111111, 0xFF4A4A4A, 0xFF2E2E2E, 0xFFFFFFFF, 0xFF2E2E2E, 32, 0);
            case "material/contrast": return new Skin(0xFF6B5300, 0xFFFFD84D, 0xFF000000, 0xFF000000, 0xFF332800, 0xFF00344F, 0xFF9CDCFF, 0xFF1C1C1C, 32, 0x80FFFFFF);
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
            case "tvos": return new Skin(0x8C17171A, 0x8C17171A, 0xFFFF8A80, 0xFFFFFFFF, 0xCCFFFFFF, 0x8C17171A, 0xFF8EE3A8, 0x8C17171A, 26, 0x33FFFFFF);
            // Material 3 Expressive: vivid containers, a light "fixed" calendar card, mixed shapes (see radii)
            case "material": return new Skin(0xFF6F43C0, 0xFFEADDFF, 0xFF6F43C0, 0xFF21005D, 0xFF4F378B, 0xFF0F5223, 0xFFB4F1BE, 0xFF8C1D53, 32, 0);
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
    /** Which widgets show: weather, calendar, prayer, media. All on by default. */
    public static boolean on(Context c, String w) { return prefs(c).getBoolean("w_" + w, true); }
    public static String side(Context c) { return prefs(c).getString("w_side", "right"); }
    public static String size(Context c) { return prefs(c).getString("w_size", "m"); }

    @Override public Part part() { return Part.WIDGETS; }

    @Override public void attach(Host h) {
        s = skin(theme, Variant.of(h.ctx(), theme));
        String sz = size(h.ctx());
        scale = "s".equals(sz) ? 0.85f : "l".equals(sz) ? 1.15f : 1f;
        col = new LinearLayout(h.ctx()); col.setOrientation(LinearLayout.VERTICAL);
        boolean left = "left".equals(side(h.ctx()));
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams((int) h.px(230 * scale), -2, (left ? Gravity.START : Gravity.END) | Gravity.TOP);
        l.topMargin = (int) h.px("mac".equals(theme) ? 110 : 96); // the other looks have a taller dock
        if (left) l.leftMargin = h.margin(); else l.rightMargin = h.margin();
        h.layer().addView(col, l);
    }

    @Override public void update(Host h) {
        if (col == null) return;
        col.removeAllViews();
        Context c = h.ctx();
        JSONObject cur = h.weatherNow();
        if (cur != null && on(c, "weather")) {
            LinearLayout w = card(h, s.weather, 0);
            add(w, lab(h, 12, 700, 0xD9FFFFFF), h.weatherText(cur.optInt("weather_code")));
            add(w, lab(h, 40, "material".equals(theme) ? 800 : 300, 0xFFFFFFFF), Math.round(cur.optDouble("temperature_2m")) + "°");
            JSONObject d = h.weatherDaily();
            JSONArray hi = d == null ? null : d.optJSONArray("temperature_2m_max"), lo = d == null ? null : d.optJSONArray("temperature_2m_min");
            if (hi != null && lo != null) add(w, lab(h, 12, 500, 0xD9FFFFFF), "H:" + Math.round(hi.optDouble(0)) + "°  L:" + Math.round(lo.optDouble(0)) + "°");
        }
        if (on(c, "calendar")) { // weekday in the accent, big day number, month
            LinearLayout k = card(h, s.calendar, 1);
            Date now = new Date(); Locale loc = Locale.forLanguageTag(h.lang());
            add(k, lab(h, 12, 700, s.calHead), fmt("EEEE", loc, h).format(now).toUpperCase(loc));
            add(k, lab(h, 40, "material".equals(theme) ? 800 : "mac".equals(theme) ? 400 : 300, s.calText), fmt("d", loc, h).format(now));
            add(k, lab(h, 12, 500, s.calSub), fmt("MMMM yyyy", loc, h).format(now));
        }
        String pl = h.nextPrayerLine();
        if (!pl.isEmpty() && on(c, "prayer")) {
            LinearLayout p = card(h, s.prayer, 2);
            add(p, lab(h, 12, 700, s.prayerHead), pl);
            add(p, lab(h, 14, 500, 0xFFFFFFFF), h.nextPrayerCountdown());
        }
        JSONObject m = h.phoneMedia();
        if (m != null && !m.optString("title").isEmpty() && on(c, "media")) {
            LinearLayout n = card(h, s.media, 3);
            add(n, lab(h, 11, 700, 0xD9FFFFFF), "♪  NOW PLAYING");
            TextView t = add(n, lab(h, 15, 700, 0xFFFFFFFF), m.optString("title"));
            t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
            if (!m.optString("artist").isEmpty()) add(n, lab(h, 12, 500, 0xD9FFFFFF), m.optString("artist")).setSingleLine();
        }
    }

    @Override public void show(boolean v) { if (col != null) col.setVisibility(v ? View.VISIBLE : View.GONE); }

    @Override public void detach(Host h) { if (col != null) h.layer().removeView(col); col = null; }

    TextView lab(Host h, float sp, int weight, int color) { return h.label(sp * scale, weight, color); }

    static SimpleDateFormat fmt(String p, Locale l, Host h) { SimpleDateFormat f = new SimpleDateFormat(p, l); f.setTimeZone(h.zone()); return f; }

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
