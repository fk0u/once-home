package tv.clean.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.I18n;

/**
 * Nothing: black (or paper white), dot-matrix letters and one red. A round clock, the date, the next prayer, four short cuts
 * and one row of round app icons; no film tips and no pictures, so it is the lightest Home there is.
 *
 * It is Clean underneath: the App library, the app menu (hold OK), the keys Home passes on and the size "u" are the same.
 * CleanHome's constructor calls the build methods below before this class's own fields would be set, so they have no initial values.
 */
final class NothingHome extends CleanHome {
    /** The widgets and the short cuts between the buttons at the top and the apps. */
    static final int MID = 2;
    private static final float EDGE = 48, SIDE = 220, GAP = 14, TOPY = 106;

    private FrameLayout board; private LinearLayout col;
    private List<View> boxes; private List<Runnable> acts; private List<String> names; // the widgets, then the short cuts
    private int wide, mid, lastWide, lastCut; // how many of them are widgets; the one in focus; where each side was left
    private Dial dial; private Beads beads; private View spot;
    private TextView time, hello, day, number, month, hijri, sky, nextHead, nextName, nextAt, nextIn;
    private List<TextView> cutText; private List<ImageView> cutIcon; private List<Integer> cutKind;
    private List<Inputs.Input> ports; private Boolean mono; private List<Boolean> glyphs;

    NothingHome(Home h) { super(h); }

    private int ink() { return own.getText(); }
    private int red() { return own.getAccent(); }
    /** The red as words on the page: a shade that stays readable on black. */
    private boolean mono() { return Cfg.p(h).getBoolean("clean_mono", true); }

    @Override float grow() { return 1.08f; }
    @Override int most() { return MAX - 1; }
    @Override int paper() { return own.getBase().get(0); }
    @Override float corner(float size) { return size / 2f; }
    @Override View[] parts() { return new View[]{board, pills, dock}; }

    // ------------------------------------------------------------------ building

    @Override void buildClock() {
        board = new FrameLayout(h); board.setClipChildren(false); addView(board, new LayoutParams(-1, -1));
        boxes = new ArrayList<>(); acts = new ArrayList<>(); names = new ArrayList<>(); cutText = new ArrayList<>(); cutIcon = new ArrayList<>(); cutKind = new ArrayList<>();
        time = text(30 * Acct.clockScale(h), 700, 0xFFFFFFFF, 0); one(time); time.setGravity(Gravity.CENTER_VERTICAL); at(time, EDGE, 26, -1, 44);
        hello = text(15, 500, 0xB3FFFFFF, 0); one(hello); hello.setGravity(Gravity.CENTER_VERTICAL); at(hello, EDGE, 31, 420, 34);

        dial = new Dial(h, own.getSurface(), ink(), red(), !Cfg.lite(h) && Ui.motion(h) > 0);
        widget(dial, 0, "tv.dot_clock", () -> h.openSheet(new ClockSheet(h)));

        FrameLayout date = card(1); widget(date, 1, "tv.home_chip_weather", h::openWeather);
        day = line(date, 19, 700, ink(), 18, 19); number = line(date, 88, 700, ink(), 18, 40);
        month = line(date, 14, 600, ink(), 18, 146); hijri = line(date, 12.5f, 500, Ui.a(0xB3, ink()), 18, 166); sky = line(date, 12.5f, 500, Ui.a(0xB3, ink()), 18, 186);
        View dot = new View(h); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(red()); dot.setBackground(g);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams((int) px(8), (int) px(8), Gravity.TOP | Gravity.RIGHT); dl.topMargin = dl.rightMargin = (int) px(20); date.addView(dot, dl);

        FrameLayout next = card(2); widget(next, 2, "tv.home_chip_prayer", h::openPrayer);
        nextHead = line(next, 12.5f, 500, Ui.a(0xB3, ink()), 18, 18); nextName = line(next, 21, 700, ink(), 18, 38); nextAt = line(next, 46, 700, ink(), 18, 78);
        nextIn = line(next, 13, 500, Ui.a(0xCC, ink()), 18, 142);
        beads = new Beads(h, ink(), red()); FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, (int) px(10), Gravity.BOTTOM); bl.leftMargin = bl.rightMargin = (int) px(19); bl.bottomMargin = (int) px(22); next.addView(beads, bl);
        wide = 3;

        col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL); col.setClipChildren(false);
        at(col, EDGE + 3 * (SIDE + GAP), TOPY, 162, SIDE);
        ports = Inputs.list(h);
        shortCuts();
    }

    private boolean forKids;
    /** The column on the right. A child's has no Wi-Fi or Bluetooth, so it is made again when the profile changes. */
    private void shortCuts() {
        while (boxes.size() > wide) { int l = boxes.size() - 1; boxes.remove(l); names.remove(l); acts.remove(l); }
        col.removeAllViews(); cutText.clear(); cutIcon.clear(); cutKind.clear(); forKids = h.kids();
        if (!h.kids()) cut(0, R.drawable.ic_wifi, "tv.cc_wifi", () -> h.openSheet(new Sheets.Popup(h, Sheets.Popup.WIFI)));
        if (!ports.isEmpty()) cut(1, R.drawable.clean_ic_input, "tv.clean_inputs", () -> { if (ports.size() == 1) Inputs.open(h, ports.get(0).id); else h.openSheet(new Sheets.Popup(h, Sheets.Popup.INPUT)); });
        else if (!h.kids()) cut(2, R.drawable.ic_bluetooth, "tv.cc_bluetooth", () -> h.openSheet(new Sheets.Popup(h, Sheets.Popup.BT))); // a box or stick has no ports of its own
        cut(3, R.drawable.ic_clock, "tv.cc_sleep_timer", () -> { h.stepSleep(1); refresh(); });
        cut(4, R.drawable.ic_toggles, "tv.dot_quick", h::openControl);
        lastCut = Math.min(lastCut, boxes.size() - wide - 1); mid = Math.min(mid, boxes.size() - 1);
    }

    /** A widget is shown at place [i] of the row. */
    private void widget(View v, int i, String name, Runnable act) {
        at(v, EDGE + i * (SIDE + GAP), TOPY, SIDE, SIDE); add(v, I18n.get(lang, name), act);
    }

    private void add(View v, String name, Runnable act) {
        final int me = boxes.size(); boxes.add(v); names.add(name); acts.add(act);
        v.setContentDescription(name); v.setOnClickListener(x -> { area = MID; mid = me; render(false); act.run(); });
    }

    private FrameLayout card(int i) { FrameLayout f = new FrameLayout(h); f.setBackground(plate(own.getSurface(), 0, own.getRadius())); return f; }

    private GradientDrawable plate(int fill, int ring, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(px(r)); if (ring != 0) g.setStroke((int) Math.max(2, px(2.5f)), ring); return g; }

    private void at(View v, float x, float y, float w, float hgt) {
        LayoutParams lp = new LayoutParams(w < 0 ? -2 : (int) px(w), hgt < 0 ? -2 : (int) px(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = (int) px(x); lp.topMargin = (int) px(y); board.addView(v, lp);
    }

    /** One line of a card. The figures are large as they are: only the words follow the text setting, or they would meet. */
    private TextView line(FrameLayout in, float size, int wght, int color, float x, float y) {
        TextView t = text(size, wght, color, 0); t.setTag(size * u * (size > 40 ? 1 : Ui.textScale(h))); one(t); t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2); lp.leftMargin = (int) px(x); lp.rightMargin = (int) px(16); lp.topMargin = (int) px(y); in.addView(t, lp);
        return t;
    }

    private static void one(TextView t) { t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); }

    /** Puts [s] in, smaller when the card is too narrow for it (a long word, a large text setting). */
    private void fit(TextView t, String s) {
        if (s.contentEquals(t.getText())) return;
        t.setText(s); float size = (Float) t.getTag(), room = px(SIDE - 34); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        float w = t.getPaint().measureText(s); if (w > room) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(size * 0.45f, size * room / w));
    }

    private void cut(int kind, int icon, String name, Runnable act) {
        LinearLayout row = new LinearLayout(h); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding((int) px(15), 0, (int) px(12), 0);
        ImageView i = new ImageView(h); i.setImageDrawable(h.getDrawable(icon).mutate()); row.addView(i, new LinearLayout.LayoutParams((int) px(17), (int) px(17)));
        TextView t = text(13, 600, 0xFFFFFFFF, 0); one(t); t.setText(I18n.get(lang, name));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.leftMargin = (int) px(10); row.addView(t, tl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, (int) px(43)); if (col.getChildCount() > 0) lp.topMargin = (int) px(16); col.addView(row, lp);
        row.setBackground(plate(own.getSurface(), 0, 21.5f)); i.setImageTintList(Ui.tint(ink()));
        cutText.add(t); cutIcon.add(i); cutKind.add(kind); add(row, I18n.get(lang, name), act);
    }

    @Override void buildTop() {
        super.buildTop();
        LayoutParams lp = (LayoutParams) pills.getLayoutParams(); lp.rightMargin = (int) px(EDGE);
    }

    /** Search, the profile when there is someone to switch to, and an update when one is waiting; Control Center is one of the short cuts. */
    @Override void buildPills() {
        pills.removeAllViews(); pillViews.clear(); pillActions.clear(); avatar = null;
        if (!h.kids() && h.updateAvailable()) pill(R.drawable.ic_download, () -> h.openSheet(new About(h))).setContentDescription(I18n.get(lang, "tv.home_chip_update"));
        if (!h.kids()) pill(R.drawable.ic_search_cari, () -> h.openSheet(new Cari(h))).setContentDescription(I18n.get(lang, "tv.cari_title"));
        if (Lock.Profiles.enabled(h).length > 1 || h.kids() || h.guest()) avatarPill();
        pillIndex = Math.max(0, Math.min(pillIndex, pillViews.size() - 1));
        for (TextView t : pillViews) stylePill(t, false);
        if (cutText != null && dock != null) { if (forKids != h.kids()) shortCuts(); cuts(); render(false); }
    }

    @Override void stylePill(TextView t, boolean focused) {
        int c = focused ? own.getButtonInk() : ink();
        t.setBackground(plate(focused ? own.getButtonFill() : own.getSurface(), 0, 20));
        for (Drawable d : t.getCompoundDrawablesRelative()) if (d != null) d.setTint(c);
        if (avatar != null && avatar.getParent() == t.getParent() && avatar.getImageTintList() != null) avatar.setImageTintList(Ui.tint(c));
    }

    @Override void buildSports() {} // no matches here, and nothing else that was not asked for

    @Override void buildDock() {
        dock = new FrameLayout(h); dock.setClipChildren(false); addView(dock, new LayoutParams(-1, -1));
        label = text(19, 700, 0xFFFFFFFF, 0); one(label);
        spot = new View(h); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(red()); spot.setBackground(g);
        glyphs = new ArrayList<>(); dockTop = px(TOPY + SIDE + 84);
    }

    @Override void setApps(List<Home.App> list) {
        String keep = read(list);
        dock.removeAllViews(); cards.clear(); raised.clear(); glyphs.clear(); mono = mono();
        int n = apps.size(); float gap = px(GAP);
        tile = Math.min(px(68) * Math.min(1.1f, Ui.textScale(h)), (W - px(2 * EDGE) - (n - 1) * gap) / n);
        put(spot, px(EDGE + 3), dockTop - px(29), px(8), px(8)); put(label, px(EDGE + 22), dockTop - px(38), px(640), px(26)); label.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) {
            App x = apps.get(i); FrameLayout card = new FrameLayout(h); ImageView img = new ImageView(h); boolean glyph = x.a == null || mono && Pack.known(h, x.a);
            glyphs.add(glyph); card.setBackground(plate(own.getSurface(), 0, tile / 2 / u));
            if (x.a == null) { img.setImageResource(x.icon); img.setImageTintList(Ui.tint(ink())); card.addView(img, new FrameLayout.LayoutParams((int) (tile * 0.40f), (int) (tile * 0.40f), Gravity.CENTER)); }
            else { card.addView(img, new FrameLayout.LayoutParams(-1, -1)); img.setScaleType(ImageView.ScaleType.FIT_XY); if (x.a.module != null) card.setAlpha(0.6f); square(x.a, img); }
            Ui.clip(card, tile / 2f); card.setContentDescription(x.name);
            final int me = i;
            card.setOnClickListener(v -> { focusGrid(me, true); launch(me); });
            card.setOnLongClickListener(v -> { focusGrid(me, true); appMenu(me); return true; });
            put(card, px(EDGE) + i * (tile + gap), dockTop, tile, tile); cards.add(card);
            if (keep != null && x.a != null && keep.equals(x.a.pkg)) index = i;
        }
        index = Math.max(0, Math.min(index, n - 1));
        if (library != null) library.load();
        post(() -> render(false));
    }

    // ------------------------------------------------------------------ one-colour icons

    private static final Map<String, Drawable> MONO = new HashMap<>();

    /** The app's mark in the ink of the page, or its own icon without colour; with "Black-and-white icons" off, as it is. */
    @Override void square(Home.App a, ImageView into) {
        if (!mono()) { into.setImageTintList(null); super.square(a, into); return; }
        boolean glyph = Pack.known(h, a); if (glyph) into.setImageTintList(Ui.tint(ink()));
        String key = a.pkg + ' ' + ink(); Drawable d = MONO.get(key);
        if (d != null) { into.setImageDrawable(d.getConstantState().newDrawable()); return; }
        Net.local.execute(() -> {
            Drawable raw = glyph ? null : HomeDock.rawIcon(h, h.getPackageManager(), a), s = glyph ? mark(a) : grey(raw == null ? a.banner : raw);
            h.ui.post(() -> { MONO.put(key, s); into.setImageDrawable(s.getConstantState().newDrawable()); });
        });
    }

    private Drawable mark(Home.App a) {
        int s = 144, in = LiveTv.PKG.equals(a.pkg) ? 6 : 40; Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Drawable m = Pack.mark(h, a, 0xFFFFFFFF);
        m.setBounds(in, in, s - in, s - in); m.draw(new Canvas(b));
        return new BitmapDrawable(h.getResources(), b);
    }

    private Drawable grey(Drawable icon) {
        int s = 144; Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        if (android.os.Build.VERSION.SDK_INT >= 33 && icon instanceof AdaptiveIconDrawable && ((AdaptiveIconDrawable) icon).getMonochrome() != null) { // the maker's own one-colour icon
            Drawable m = ((AdaptiveIconDrawable) icon).getMonochrome().mutate(); int o = s / 5; m.setTint(ink()); m.setBounds(-o, -o, s + o, s + o); m.draw(c);
            return new BitmapDrawable(h.getResources(), b);
        }
        ColorMatrix m = new ColorMatrix(); m.setSaturation(0); ColorMatrix soft = new ColorMatrix(new float[]{0.92f, 0, 0, 0, 8, 0, 0.92f, 0, 0, 8, 0, 0, 0.92f, 0, 8, 0, 0, 0, 1, 0}); m.postConcat(soft);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG); p.setColorFilter(new ColorMatrixColorFilter(m));
        Bitmap full = ((BitmapDrawable) Tile.square(h, icon)).getBitmap(); c.drawBitmap(full, null, new android.graphics.Rect(0, 0, s, s), p);
        return new BitmapDrawable(h.getResources(), b);
    }

    // ------------------------------------------------------------------ focus

    @Override void render(boolean animate) {
        if (dock == null || label == null || boxes == null) return;
        long d = animate && Ui.motion(h) > 0 ? 160 : 0;
        for (int i = 0; i < pillViews.size(); i++) { boolean f = area == TOP && pillIndex == i; if (turned((View) pillViews.get(i).getParent(), f)) stylePill(pillViews.get(i), f); }
        for (int i = 0; i < boxes.size(); i++) {
            boolean f = area == MID && mid == i; View v = boxes.get(i);
            if (!turned(v, f)) continue;
            if (v == dial) dial.ring(f ? own.getFocus() : 0);
            else if (i < wide) v.setBackground(plate(own.getSurface(), f ? own.getFocus() : 0, own.getRadius()));
            else { v.setBackground(plate(f ? own.getButtonFill() : own.getSurface(), 0, 21.5f)); int c = f ? own.getButtonInk() : ink(); cutText.get(i - wide).setTextColor(c); cutIcon.get(i - wide).setImageTintList(Ui.tint(c)); }
        }
        for (int i = 0; i < cards.size(); i++) {
            boolean f = area == GRID && i == index; FrameLayout v = cards.get(i);
            if (!turned(v, f)) continue;
            v.animate().scaleX(f ? grow() : 1f).scaleY(f ? grow() : 1f).setDuration(d).start();
            if (glyphs.get(i)) { v.setBackground(plate(f ? own.getButtonFill() : own.getSurface(), 0, tile / 2 / u)); ((ImageView) v.getChildAt(0)).setImageTintList(Ui.tint(f ? own.getButtonInk() : ink())); }
            else v.setForeground(f ? plate(0, own.getFocus(), tile / 2 / u) : null);
        }
        String s = area == GRID && index < apps.size() ? apps.get(index).name : area == MID ? names.get(mid) : pillIndex < pillViews.size() ? String.valueOf(pillViews.get(pillIndex).getContentDescription()) : "";
        label.setText(s.toUpperCase(Locale.forLanguageTag(lang)));
    }

    // ------------------------------------------------------------------ keys: every step goes to the nearest thing in that direction

    private float middle(View v) { float x = v.getWidth() / 2f; for (View p = v; p != this && p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) x += p.getLeft(); return x; }

    private int nearest(List<? extends View> l, int from, int to, float x) {
        int best = from; for (int i = from; i < to; i++) if (Math.abs(middle(l.get(i)) - x) < Math.abs(middle(l.get(best)) - x)) best = i;
        return best;
    }

    private void toMid(int i) { area = MID; mid = i; if (i < wide) lastWide = i; else lastCut = i - wide; }
    private void toDock(float x) { area = GRID; if (!cards.isEmpty()) index = nearest(cards, 0, cards.size(), x); }

    @Override boolean keyDown(int k, KeyEvent e) {
        if (library != null) return library.key(k, e);
        int cuts = boxes.size() - wide;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: {
                int step = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (area == TOP) pillIndex = Math.max(0, Math.min(pillViews.size() - 1, pillIndex + step));
                else if (area == GRID) index = Math.max(0, Math.min(apps.size() - 1, index + step));
                else if (mid >= wide) { if (step < 0) toMid(wide - 1); }
                else if (mid + step >= wide) toMid(wide + Math.min(lastCut, cuts - 1));
                else toMid(Math.max(0, mid + step));
                render(true); return true;
            }
            case KeyEvent.KEYCODE_DPAD_UP:
                if (area == GRID && !cards.isEmpty()) { float x = middle(cards.get(index)); toMid(x > middle(col) - col.getWidth() / 2f ? boxes.size() - 1 : nearest(boxes, 0, wide, x)); }
                else if (area == MID && mid > wide) toMid(mid - 1);
                else if (area == MID && !pillViews.isEmpty()) { area = TOP; pillIndex = pillViews.size() - 1; }
                render(true); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (area == TOP) toMid(cuts > 0 ? wide : wide - 1);
                else if (area == MID && mid >= wide && mid + 1 < boxes.size()) toMid(mid + 1);
                else if (area == MID) toDock(middle(boxes.get(mid)));
                render(true); return true;
        }
        return super.keyDown(k, e); // OK, Back to the apps, the App library and Control Center
    }

    @Override boolean keyUp(int k, KeyEvent e) {
        boolean ok = (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && library == null && area == MID && okDown && !longFired && !e.isCanceled();
        if (!ok) return super.keyUp(k, e);
        okDown = false; acts.get(mid).run();
        return true;
    }

    // ------------------------------------------------------------------ what the widgets say

    @Override void drawTime() {
        if (nextIn == null) return;
        Locale loc = Locale.forLanguageTag(lang);
        time.setText(form(Acct.clockPattern(h, !Cfg.lite(h)), loc, Prayer.tz(h), System.currentTimeMillis()).toUpperCase(loc));
        time.measure(0, 0); ((LayoutParams) hello.getLayoutParams()).leftMargin = (int) px(EDGE + 14) + time.getMeasuredWidth(); hello.requestLayout();
    }

    @Override void refresh() {
        if (nextIn == null) return;
        if (mono != null && mono != mono()) { setApps(h.dock); if (library != null) { closeLibrary(); } }
        android.content.SharedPreferences c = Cfg.p(h); TimeZone tz = Prayer.tz(h); Locale loc = Locale.forLanguageTag(lang); Calendar now = Calendar.getInstance(tz);
        drawTime();
        String who = h.guest() || h.kids() ? "" : Cfg.s(h, "user_name", R.string.user_name), hi = I18n.greeting(lang, now.get(Calendar.HOUR_OF_DAY), who);
        hello.setText(hi); hello.setVisibility(Acct.greeting(h) && c.getBoolean("min_greet", true) ? VISIBLE : INVISIBLE);

        fit(day, form("EEEE", loc, tz, now.getTimeInMillis()).toUpperCase(loc)); fit(number, String.valueOf(now.get(Calendar.DAY_OF_MONTH))); fit(month, form("MMMM yyyy", loc, tz, now.getTimeInMillis()));
        String hj = c.getBoolean("min_hijri", true) ? Hijri.today(lang, tz) : ""; hijri.setText(hj);
        JSONObject cur = h.weather == null ? null : h.weather.optJSONObject("current");
        String temp = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "°", sum = cur == null ? "" : Weather.text(h, cur.optInt("weather_code"));
        Object[] n = c.getBoolean("min_prayer", true) ? Prayer.next(h) : null;
        sky.setText(n == null || !c.getBoolean("min_weather", true) ? "" : temp + "  " + sum); // the third card has the weather when it has no prayer to show

        if (n != null) {
            boolean islam = Prayer.islam(h);
            nextHead.setText(I18n.get(lang, islam ? "tv.min_prayer" : "faith.schedule")); fit(nextName, Prayer.label(h, n[0]).toUpperCase(loc));
            fit(nextAt, form(Acct.clockPattern(h, false), loc, tz, (Long) n[1]).toUpperCase(loc)); nextIn.setText(Prayer.countdown(h, (Long) n[1]));
            List<Long> all = new ArrayList<>(); for (Map.Entry<String, Long> t : Prayer.times(h).entrySet()) if (!islam || Prayer.adzanCapable(t.getKey())) all.add(t.getValue());
            beads.set(all, (Long) n[1]); act(2, "tv.home_chip_prayer", h::openPrayer);
        } else {
            nextHead.setText(Cfg.s(h, "city", R.string.city)); fit(nextName, (cur == null ? I18n.get(lang, "tv.home_chip_weather") : sum).toUpperCase(loc)); fit(nextAt, cur == null ? "–" : temp);
            JSONObject daily = h.weather == null ? null : h.weather.optJSONObject("daily"); org.json.JSONArray hiT = daily == null ? null : daily.optJSONArray("temperature_2m_max"), loT = daily == null ? null : daily.optJSONArray("temperature_2m_min");
            nextIn.setText(hiT == null || loT == null || hiT.length() == 0 || loT.length() == 0 ? "" : "↑ " + Math.round(hiT.optDouble(0)) + "°   ↓ " + Math.round(loT.optDouble(0)) + "°");
            boolean lost = cur == null && Prayer.coords(h) == null && !h.kids(); // no city yet: the card asks for one instead of staying empty
            if (lost) nextIn.setText(I18n.get(lang, "setup.city_search"));
            beads.set(null, 0); act(2, lost ? "setup.city_search" : "tv.home_chip_weather", h::openWeather);
        }
        cuts();
    }

    private void act(int i, String name, Runnable r) { names.set(i, I18n.get(lang, name)); acts.set(i, r); boxes.get(i).setContentDescription(names.get(i)); boxes.get(i).setOnClickListener(x -> { area = MID; mid = i; render(false); r.run(); }); }

    private static String form(String pattern, Locale loc, TimeZone tz, long at) { SimpleDateFormat f = new SimpleDateFormat(pattern, loc); f.setTimeZone(tz); return f.format(new java.util.Date(at)); }

    /** The state on each short cut: the network, the port in use, the minutes left. */
    private void cuts() {
        for (int i = 0; i < cutText.size(); i++) {
            String s = null;
            switch (cutKind.get(i)) {
                case 0: s = Sheets.Control.ssid(h); break;
                case 1: for (Inputs.Input in : Inputs.list(h)) if (s == null) s = in.title(); break; // what is on comes first
                case 3: { int left = h.remote == null ? 0 : h.sleepLeft(); s = left == 0 ? I18n.get(lang, "tv.cc_sleep_timer") : I18n.get(lang, "tv.cc_min_left", String.valueOf(left)); break; }
            }
            if (s != null) cutText.get(i).setText(s);
        }
    }

    // ------------------------------------------------------------------ pieces

    /** The day's prayers as beads: past ones faint, the next one red. */
    private static final class Beads extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final int ink, red; private List<Long> at; private long next;
        Beads(android.content.Context c, int ink, int red) { super(c); this.ink = ink; this.red = red; }
        void set(List<Long> at, long next) { this.at = at; this.next = next; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (at == null || at.isEmpty()) return;
            float r = getHeight() * 0.4f, step = Math.min((getWidth() - 2 * r) / Math.max(1, at.size() - 1), getHeight() * 2.6f);
            for (int i = 0; i < at.size(); i++) { long t = at.get(i); p.setColor(t == next ? red : Ui.a(t < System.currentTimeMillis() ? 0x40 : 0xCC, ink)); c.drawCircle(r + i * step, getHeight() / 2f, r, p); }
        }
    }

    /** The clock over the whole screen, from its widget: any key goes back. */
    static final class ClockSheet extends FrameLayout implements Sheet {
        private final Home h;
        ClockSheet(Home h) { super(h); this.h = h; addView(new Clock(h), new LayoutParams(-1, -1)); setClickable(true); setOnClickListener(v -> h.closeSheet()); }
        @Override public boolean key(KeyEvent e) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) h.closeSheet();
            return true;
        }
        @Override public void onClose() {}
        @Override public boolean stays() { return false; }
    }

    /** The clock as a screen of its own, and as the screensaver: always black, and it moves a little every minute so nothing burns in. */
    static final class Clock extends FrameLayout {
        private final FrameLayout in; private final TextView day, date, next; private final String lang; private final TimeZone tz; private int turn;
        private final Runnable tick = new Runnable() { @Override public void run() { show(); postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); } };

        Clock(android.content.Context c) {
            super(c); setBackgroundColor(Color.BLACK); lang = TvViewer.get(c).getLanguage(); tz = Prayer.tz(c);
            float u = c.getResources().getDisplayMetrics().widthPixels / 960f; int white = 0xFFFFFFFF, red = tech.kousozo.tahoetv.core.MyTheme.nothing(false).getAccent();
            in = new FrameLayout(c); addView(in, new LayoutParams(-1, -1));
            LayoutParams dl = new LayoutParams((int) (380 * u), (int) (380 * u), Gravity.CENTER_VERTICAL | Gravity.LEFT); dl.leftMargin = (int) (96 * u);
            in.addView(new Dial(c, 0, white, red, !Cfg.lite(c)), dl);
            LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
            day = word(c, 30 * u, 700, white); date = word(c, 17 * u, 500, 0xB3FFFFFF); next = word(c, 17 * u, 500, 0xB3FFFFFF);
            col.addView(day); LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(-1, -2); a.topMargin = (int) (14 * u); col.addView(date, a); LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(-1, -2); b.topMargin = (int) (8 * u); col.addView(next, b);
            LayoutParams cl = new LayoutParams((int) (360 * u), -2, Gravity.CENTER_VERTICAL | Gravity.LEFT); cl.leftMargin = (int) (540 * u); in.addView(col, cl);
        }

        private static TextView word(android.content.Context c, float px, int wght, int color) {
            TextView t = new TextView(c); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px * Ui.textScale(c)); t.setTypeface(wght >= 700 && Ui.DOTS ? Ui.font(c, "dot", 400) : Ui.font(c, wght)); t.setTextColor(color); t.setIncludeFontPadding(false); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END);
            return t;
        }

        private void show() {
            Locale loc = Locale.forLanguageTag(lang); long now = System.currentTimeMillis(); android.content.Context c = getContext();
            day.setText(form("EEEE d", loc, tz, now).toUpperCase(loc));
            String hj = Hijri.today(lang, tz); date.setText(form("MMMM yyyy", loc, tz, now) + (hj.isEmpty() ? "" : "\n" + hj));
            Object[] n = Prayer.next(c); next.setText(n == null ? "" : Prayer.label(c, n[0]) + "  " + form(Acct.clockPattern(c, false), loc, tz, (Long) n[1]) + "  ·  " + Prayer.countdown(c, (Long) n[1]));
            float step = getResources().getDisplayMetrics().widthPixels / 960f * 4; int[] x = {0, 1, 2, 1, 0, -1, -2, -1}, y = {-1, 0, 1, 2, 1, 0, -1, -2};
            in.setTranslationX(x[turn % 8] * step); in.setTranslationY(y[turn % 8] * step); turn++;
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); tick.run(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
    }
}
