package tv.clean.home.theme.mac;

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
import tv.clean.home.theme.Component;
import tv.clean.home.theme.Host;
import tv.clean.home.theme.Part;

/** macOS-style desktop widgets down the right side: weather (with today's high/low), a calendar day,
 *  the next prayer, and phone now-playing when there is one. */
public final class MacWidgets implements Component {
    LinearLayout col;

    @Override public Part part() { return Part.WIDGETS; }

    @Override public void attach(Host h) {
        col = new LinearLayout(h.ctx()); col.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams((int) h.px(230), -2, Gravity.END | Gravity.TOP);
        l.topMargin = (int) h.px(110); l.rightMargin = h.margin();
        h.layer().addView(col, l);
    }

    @Override public void update(Host h) {
        if (col == null) return;
        col.removeAllViews();
        JSONObject cur = h.weatherNow();
        if (cur != null) {
            LinearLayout w = card(h, 0xFF2F6FB8);
            add(w, h.label(12, 700, 0xD9FFFFFF), h.weatherText(cur.optInt("weather_code")));
            add(w, h.label(40, 300, 0xFFFFFFFF), Math.round(cur.optDouble("temperature_2m")) + "°");
            JSONObject d = h.weatherDaily();
            JSONArray hi = d == null ? null : d.optJSONArray("temperature_2m_max"), lo = d == null ? null : d.optJSONArray("temperature_2m_min");
            if (hi != null && lo != null) add(w, h.label(12, 500, 0xD9FFFFFF), "H:" + Math.round(hi.optDouble(0)) + "°  L:" + Math.round(lo.optDouble(0)) + "°");
        }
        { // calendar: weekday in red, big day number, month
            LinearLayout c = card(h, 0xFFF2F2F7);
            Date now = new Date(); Locale loc = Locale.forLanguageTag(h.lang());
            add(c, h.label(12, 700, 0xFFE5484D), fmt("EEEE", loc, h).format(now).toUpperCase(loc));
            add(c, h.label(40, 400, 0xFF1C1C1E), fmt("d", loc, h).format(now));
            add(c, h.label(12, 500, 0xFF6E6E73), fmt("MMMM yyyy", loc, h).format(now));
        }
        String pl = h.nextPrayerLine();
        if (!pl.isEmpty()) {
            LinearLayout p = card(h, 0xFF3A3A3C);
            add(p, h.label(12, 700, 0xFF8EE3A8), pl);
            add(p, h.label(14, 500, 0xFFFFFFFF), h.nextPrayerCountdown());
        }
        JSONObject m = h.phoneMedia();
        if (m != null && !m.optString("title").isEmpty()) {
            LinearLayout n = card(h, 0xFF5B2A86);
            add(n, h.label(11, 700, 0xD9FFFFFF), "♪  NOW PLAYING");
            TextView t = add(n, h.label(15, 700, 0xFFFFFFFF), m.optString("title"));
            t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
            if (!m.optString("artist").isEmpty()) add(n, h.label(12, 500, 0xD9FFFFFF), m.optString("artist")).setSingleLine();
        }
    }

    @Override public void show(boolean v) { if (col != null) col.setVisibility(v ? View.VISIBLE : View.GONE); }

    @Override public void detach(Host h) { if (col != null) h.layer().removeView(col); col = null; }

    static SimpleDateFormat fmt(String p, Locale l, Host h) { SimpleDateFormat f = new SimpleDateFormat(p, l); f.setTimeZone(h.zone()); return f; }

    static TextView add(LinearLayout parent, TextView t, String s) { t.setText(s); parent.addView(t); return t; }

    LinearLayout card(Host h, int color) {
        LinearLayout c = new LinearLayout(h.ctx()); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding((int) h.px(16), (int) h.px(12), (int) h.px(16), (int) h.px(12));
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(h.px(20)); c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = (int) h.px(12);
        col.addView(c, lp);
        return c;
    }
}
