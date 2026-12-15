package tv.clean.home;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.Epg;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;
import tech.kousozo.tahoetv.core.OnboardingText;
import tv.clean.home.theme.Variant;

/** The Figma theme drafts as Home. Content first off (v1): Mac (menu bar, desktop widgets, the Dock), Ringkas
 *  (big clock, channel cards, squircle apps, One UI widgets) and Material (a tonal clock card, mixed-shape apps, a nav
 *  pill); tvOS, Classic and Clean keep Home's own v1 layout. Content first (the v2 screen drafts, opt-in): Home leads with what's on, then the apps. One layout per look, on the
 *  1920x1080 grid of the Figma frames: Mac (an ONCE Live window beside the desktop widgets), Ringkas (a continue-watching
 *  card), Material (tabs, a hero banner, shaped app icons), Clean (a hero card and the Game Day column) and Classic
 *  (a poster shelf over a grid). tvOS keeps Home's own hero. Plain Views with native D-pad focus, like MediaHome. */
final class FirstHome extends FrameLayout {
    private final Home h;
    private final float S;
    private final String lang, look;
    private final boolean light, dark;
    private final int ink, ink2, ring;
    private View primary, last;
    private String sig = "";
    private boolean hasRecent;
    private List<LocalTv.Entry> chans = new ArrayList<>();
    private final List<Runnable> ticks = new ArrayList<>(); // texts that follow the clock, the weather and the prayer times
    private FrameLayout body; // Material: slides up to show the bottom row

    /** Content first replaces Home's v1 layout in these looks; tvOS leads with its own hero instead. */
    static boolean wanted(Context c) {
        if (TvViewer.simpleMode(c)) return false;
        String s = Cfg.p(c).getString("home_style", "tvos");
        if (!Home.contentFirst(c)) return "mac".equals(s) || "compact".equals(s) || "material".equals(s); // v1: the calm Home of the drafts (tvOS, Classic and Clean keep Home's own)
        return "mac".equals(s) || "compact".equals(s) || "material".equals(s) || "classic".equals(s) || "minimal".equals(s);
    }

    FirstHome(Home h) {
        super(h);
        this.h = h;
        S = h.W / 1920f;
        lang = TvViewer.get(h).getLanguage();
        look = Cfg.p(h).getString("home_style", "tvos");
        light = Variant.light(h);
        dark = "night".equals(Variant.of(h, look));
        ink = light ? 0xFF15171C : 0xFFFFFFFF;
        ink2 = light ? 0x9915171C : 0xB3FFFFFF;
        ring = "mac".equals(look) ? 0xFF0A84FF : light ? 0xFF2F6BFF : 0xFFFFFFFF;
        setClipChildren(false); setClipToPadding(false);
    }

    // ------------------------------------------------------------------ lifecycle

    /** Rebuilds when the channels, the apps or the posters changed (and every five minutes, for the programme titles); else only the texts. */
    void refresh() {
        String s = signature();
        if (!s.equals(sig)) { sig = s; build(); }
        tick();
    }

    /** The clock, the weather and the prayer line. */
    void tick() { for (Runnable r : ticks) r.run(); }

    void focusFirst() { if (primary != null) primary.requestFocus(); }

    /** Left and right stay on the row: past its end nothing moves (Android would jump to whatever lies up there, like the profile button). */
    @Override public View focusSearch(View focused, int direction) {
        View next = super.focusSearch(focused, direction);
        if (next == null || focused == null || (direction != FOCUS_LEFT && direction != FOCUS_RIGHT) || !inside(next) || !inside(focused)) return next;
        android.graphics.Rect a = new android.graphics.Rect(), b = new android.graphics.Rect();
        focused.getDrawingRect(a); offsetDescendantRectToMyCoords(focused, a);
        next.getDrawingRect(b); offsetDescendantRectToMyCoords(next, b);
        return b.bottom <= a.top || b.top >= a.bottom ? focused : next;
    }

    private boolean inside(View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == this) return true;
        return false;
    }

    private View parked;
    /** Home is covered (launchpad, a sheet, ONCE Live): remember the focused item before Android hands focus elsewhere. */
    void park() { if (parked == null) parked = last; }
    boolean parked() { return parked != null; }

    /** Back to where focus was (after the launchpad or a sheet), else the main button. */
    void focusLast() {
        View v = parked != null ? parked : last;
        parked = null;
        if (v != null && v.isAttachedToWindow()) v.requestFocus(); else focusFirst();
    }

    private String signature() {
        StringBuilder b = new StringBuilder(lang);
        List<LocalTv.Entry> ch = Live.cached;
        if (ch != null) for (int i = 0; i < Math.min(10, ch.size()); i++) { LocalTv.Entry e = ch.get(i); b.append('|').append(e.getName()).append('@').append(e.getChannel().getUrl()).append('/').append(e.getCategory()); } // a refreshed source or category replaces the card
        b.append('#').append(recent());
        b.append('#'); for (Home.App a : h.dock) b.append(a.pkg).append(',');
        b.append('#'); for (Trending.Video v : h.posters()) b.append(v.id).append(',');
        JSONObject m = h.phoneMedia();
        b.append('#').append(m == null ? "" : m.optString("title") + "/" + m.optString("artist")); // a new song redraws the music widget
        b.append('#').append(Hero.wallPick(h)).append(Hero.hasMine(h)).append(Cfg.p(h).getString("app_art", "theme")); // a new background or icon style redraws the layout
        b.append('#').append(System.currentTimeMillis() / 300_000);
        return b.toString();
    }

    private void build() {
        View f = findFocus();
        Object key = f == null ? null : f.getTag();
        boolean hadContent = primary != null && !chans.isEmpty(); // the first build may come before the channels: then focus the main button once they are in
        removeAllViews(); ticks.clear(); primary = null; last = null; body = null;
        chans = channels();
        if (!Home.contentFirst(h)) switch (look) { // v1: the look's calm Home
            case "mac": macV1(); break;
            case "compact": ringkasV1(); break;
            default: materialV1(); break;
        } else switch (look) { // v2: content first
            case "mac": mac(); break;
            case "compact": ringkas(); break;
            case "material": material(); break;
            case "classic": klasik(); break;
            default: clean(); break;
        }
        if (f != null) {
            View v = key == null || !hadContent ? null : findViewWithTag(key);
            if (v != null) v.requestFocus(); else focusFirst();
        }
    }

    // ------------------------------------------------------------------ Mac: menu bar, desktop widgets, an ONCE Live window, the Dock

    private FrameLayout winBody;

    private void mac() {
        // menu bar
        LinearLayout bar = new LinearLayout(h); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(dark ? 0x66000000 : 0x33000000);
        bar.setPadding(px(96), 0, px(96), 0);
        TextView brand = tv("ONCE", 26, 800, 0xFFFFFFFF); bar.addView(brand);
        menu(bar, I18n.get(lang, "tv.mh_tab_apps"), "m:apps", h::openPad);
        menu(bar, I18n.get(lang, "tv.mh_tab_media"), "m:live", () -> h.start(new Intent(h, LiveTv.class)));
        menu(bar, I18n.get(lang, "tv.mh_tab_schedule"), "m:guide", () -> h.start(new Intent(h, Live.class)));
        if (!h.kids()) menu(bar, I18n.get(lang, "tv.v2_settings"), "m:set", () -> h.openSheet(new Pengaturan(h)));
        bar.addView(new View(h), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(Ui.icon(h, R.drawable.ic_wifi, 0, 0xFFFFFFFF), new LinearLayout.LayoutParams(px(30), px(30)));
        if (!h.kids()) roundIcon(bar, R.drawable.ic_search_cari, "m:find", 44, 0, 0xFFFFFFFF, () -> h.openSheet(new Cari(h)));
        roundIcon(bar, R.drawable.ic_toggles, "m:cc", 44, 0, 0xFFFFFFFF, h::openControl);
        TextView when = tv("", 24, 600, 0xFFFFFFFF); when.setPadding(px(20), 0, 0, 0);
        bar.addView(when);
        ticks.add(() -> when.setText(fmt("EEE d MMM") + "  " + h.clock.getText()));
        addView(bar, at(0, 0, 1920, 54));

        // desktop widgets
        int card = dark ? 0x8C1C1C1E : 0x40FFFFFF, cardLine = 0x33FFFFFF;
        FrameLayout w1 = panel(card, cardLine, 34); addView(w1, at(96, 91, 379, 175));
        TextView city = tv(Cfg.s(h, "city", R.string.city), 26, 600, 0xFFFFFFFF); w1.addView(city, at(26, 22, 280, -1));
        ImageView wi = Ui.icon(h, R.drawable.ic_cloud, 0, 0xFFFFFFFF); w1.addView(wi, at(310, 22, 40, 40));
        TextView temp = tv("", 66, 300, 0xFFFFFFFF); w1.addView(temp, at(26, 58, 300, -1));
        TextView wsub = tv("", 20, 500, 0xCCFFFFFF); w1.addView(wsub, at(26, 134, 330, -1));
        ticks.add(() -> {
            JSONObject cur = h.weatherNow();
            if (cur == null) { temp.setText("—"); wsub.setText(""); return; }
            temp.setText(Math.round(cur.optDouble("temperature_2m")) + "°");
            wi.setImageResource(Weather.icon(cur.optInt("weather_code"), cur.optInt("is_day", 1) == 1));
            wsub.setText(h.weatherText(cur.optInt("weather_code")) + hiLo());
        });
        FrameLayout w2 = panel(card, cardLine, 34); addView(w2, at(96, 288, 180, 180));
        TextView wd = tv("", 20, 700, 0xFFFF6B5E); w2.addView(wd, at(22, 22, 150, -1));
        TextView day = tv("", 64, 300, 0xFFFFFFFF); w2.addView(day, at(22, 56, 150, -1));
        TextView mon = tv("", 20, 600, 0xCCFFFFFF); w2.addView(mon, at(22, 136, 150, -1));
        ticks.add(() -> { wd.setText(fmt("EEEE").toUpperCase(Locale.ROOT)); day.setText(fmt("d")); mon.setText(fmt("MMM")); });
        FrameLayout w3 = panel(card, cardLine, 34); addView(w3, at(295, 288, 180, 180));
        TextView pn = tv("", 20, 700, 0xFF5FD38A); w3.addView(pn, at(22, 22, 150, -1));
        TextView pt = tv("", 44, 400, 0xFFFFFFFF); w3.addView(pt, at(22, 62, 150, -1));
        TextView pc = tv("", 20, 600, 0xCCFFFFFF); w3.addView(pc, at(22, 136, 150, -1));
        ticks.add(() -> { String[] p = prayer(); pn.setText(p[0]); pt.setText(p[1]); pc.setText(h.nextPrayerCountdown()); });
        if (h.phoneMedia() != null) {
            FrameLayout w4 = panel(card, cardLine, 34); addView(w4, at(96, 490, 379, 160));
            FrameLayout art = new FrameLayout(h); art.setBackground(round(0xFF34C759, 18));
            art.addView(Ui.icon(h, R.drawable.ic_music, 0, 0xFFFFFFFF), new LayoutParams(px(40), px(40), Gravity.CENTER));
            w4.addView(art, at(24, 24, 90, 90));
            TextView mt = tv(h.phoneMedia().optString("title"), 24, 600, 0xFFFFFFFF); w4.addView(mt, at(134, 34, 220, -1));
            TextView ma = tv(h.phoneMedia().optString("artist"), 20, 500, 0xB3FFFFFF); w4.addView(ma, at(134, 74, 220, -1));
            View track = new View(h); track.setBackground(round(0x4DFFFFFF, 3)); w4.addView(track, at(24, 132, 331, 6));
        }

        // the ONCE Live window
        FrameLayout win = panel(dark ? 0xF21E1E20 : 0xE62A2A2C, 0x33FFFFFF, 26);
        win.setElevation(px(24));
        addView(win, at(511, 91, 1313, 696));
        for (int i = 0; i < 3; i++) { View d = new View(h); d.setBackground(oval(new int[]{0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840}[i])); win.addView(d, at(22 + i * 30, 21, 18, 18)); }
        TextView wt = tv("ONCE Live", 24, 700, 0xE6FFFFFF); wt.setGravity(Gravity.CENTER); win.addView(wt, at(0, 16, 1313, -1));
        View side = new View(h); side.setBackgroundColor(0x14FFFFFF); win.addView(side, at(0, 60, 290, 636));
        LinearLayout cats = new LinearLayout(h); cats.setOrientation(LinearLayout.VERTICAL);
        win.addView(cats, at(12, 74, 266, -1));
        winBody = new FrameLayout(h); winBody.setClipChildren(false);
        win.addView(winBody, at(290, 60, 1023, 636));
        List<LocalTv.Category> cs = categories();
        for (int i = 0; i < cs.size(); i++) {
            final LocalTv.Category cat = cs.get(i);
            LinearLayout row = new LinearLayout(h); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(px(16), 0, px(16), 0);
            row.addView(Ui.icon(h, i == 0 ? R.drawable.ic_tv : R.drawable.ic_star, 0, 0xFF64A8FF), new LinearLayout.LayoutParams(px(26), px(26)));
            TextView t = tv(cat == null ? I18n.get(lang, "tv.v2_all") : OnboardingText.INSTANCE.category(lang, cat), 24, 500, 0xFFFFFFFF);
            t.setPadding(px(14), 0, 0, 0); row.addView(t);
            row.setTag("c:" + (cat == null ? "" : cat.name()));
            focusable(row, 12, () -> h.start(new Intent(h, LiveTv.class)), f -> {
                row.setBackground(f ? round(0xFF0A84FF, 12) : null);
                if (f) fillWindow(cat);
            }, false);
            cats.addView(row, new LinearLayout.LayoutParams(-1, px(58)));
        }
        fillWindow(null);

        // the Dock
        List<Home.App> apps = h.dock;
        int n = Math.min(apps.size(), 9), icon = 104, gap = 22, pad = 14;
        float dw = (n + 1) * icon + n * gap + 2 * pad, dx = (1920 - dw) / 2f;
        View band = new View(h); band.setBackground(box(dark ? 0xB81C1C1E : 0x66FFFFFF, 0x40FFFFFF, 1, 30));
        addView(band, at(dx, 1080 - 26 - icon - 2 * pad, dw, icon + 2 * pad));
        TextView tip = tv("", 22, 600, 0xFFFFFFFF); tip.setPadding(px(18), px(8), px(18), px(8)); tip.setBackground(round(0xD9303032, 12)); tip.setAlpha(0f);
        addView(tip, at(0, 0, -1, -1));
        for (int i = 0; i <= n; i++) {
            final boolean pad0 = i == n;
            final Home.App a = pad0 ? null : apps.get(i);
            ImageView iv = new ImageView(h);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (a != null) { iv.setImageDrawable(a.banner); if (!a.icon) { iv.setScaleType(ImageView.ScaleType.CENTER_CROP); Ui.clip(iv, px(24)); } }
            else { iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF)); iv.setPadding(px(26), px(26), px(26), px(26)); iv.setBackground(round(0xFF5E5CE6, 24)); }
            float x = dx + pad + i * (icon + gap), y = 1080 - 26 - pad - icon;
            iv.setTag(pad0 ? "d:all" : "d:" + a.pkg);
            String label = a == null ? I18n.get(lang, "tv.v2_all_apps") : a.label;
            iv.setContentDescription(label);
            focusable(iv, 24, () -> { if (a == null) h.openPad(); else h.launch(a.launch, a, null); }, f -> {
                if (!f) { tip.animate().alpha(0f).setDuration(Ui.dur(h, Ui.FAST)).start(); return; }
                tip.setText(label);
                tip.measure(0, 0);
                tip.setTranslationX(px(x + icon / 2f) - tip.getMeasuredWidth() / 2f); tip.setTranslationY(px(y - 70));
                tip.animate().alpha(1f).setDuration(Ui.dur(h, Ui.FAST)).start();
            }, true);
            iv.setPivotY(px(icon)); // the Dock magnifies upwards
            addView(iv, at(x, y, icon, icon));
            if (a != null && a.pkg.equals(LiveTv.PKG) && primary == null) primary = iv;
        }
        tip.bringToFront();
        if (primary == null && winHero != null) primary = winHero;
    }

    private View winHero;

    /** The window's content for one category: the hero channel, then "Up next". */
    private void fillWindow(LocalTv.Category cat) {
        if (winBody == null) return;
        String key = "w:" + (cat == null ? "" : cat.name());
        if (key.equals(winBody.getTag())) return;
        winBody.setTag(key);
        winBody.removeAllViews();
        List<LocalTv.Entry> list = new ArrayList<>();
        if (cat == null) list.addAll(chans); // "All": recently watched first
        else if (Live.cached != null) for (LocalTv.Entry e : Live.cached) { if (cat == e.getCategory()) list.add(e); if (list.size() >= 4) break; }
        if (list.isEmpty()) return;
        LocalTv.Entry e = list.get(0);
        FrameLayout hero = shot(e, 972, 400, 18);
        hero.addView(shade(0x00000000, 0xCC000000), new LayoutParams(-1, -1));
        hero.addView(liveBadge(), at(30, 26, -1, -1));
        TextView t = tv(title(e), 52, 700, 0xFFFFFFFF); hero.addView(t, at(30, 268, 900, -1));
        TextView sub = tv(e.getName() + "  ·  " + category(e), 24, 500, 0xCCFFFFFF); hero.addView(sub, at(30, 336, 900, -1));
        hero.setTag("wh");
        focusable(hero, 18, () -> open(e), null, true);
        winBody.addView(hero, at(26, 18, 972, 400));
        winHero = hero;
        TextView up = tv(I18n.get(lang, "tv.v2_next"), 22, 600, 0x99FFFFFF); winBody.addView(up, at(30, 440, 500, -1));
        for (int i = 1; i < Math.min(4, list.size()); i++) {
            LocalTv.Entry x = list.get(i);
            FrameLayout c = shot(x, 307, 110, 10);
            c.setTag("wn:" + i);
            focusable(c, 10, () -> open(x), null, true);
            winBody.addView(c, at(26 + (i - 1) * 332, 476, 307, 110));
            TextView l = tv(x.getName() + nextTime(x), 20, 500, 0xE6FFFFFF); winBody.addView(l, at(26 + (i - 1) * 332, 596, 307, -1));
        }
    }

    // ------------------------------------------------------------------ Ringkas (One UI): clock, a continue card, live + weather, on-now cards, app chips

    private void ringkas() {
        TextView clock = tv("", 96, 700, ink); addView(clock, at(96, 52, -1, -1));
        TextView date = tv("", 30, 500, ink2); addView(date, at(380, 74, -1, -1));
        ticks.add(() -> { clock.setText(h.clock.getText()); date.setText(fmt("EEEE, d MMMM")); });
        LinearLayout right = new LinearLayout(h); right.setGravity(Gravity.CENTER_VERTICAL);
        int bub = light ? 0xE6FFFFFF : 0x33FFFFFF;
        if (!h.kids()) roundIcon(right, R.drawable.ic_search_cari, "r:find", 76, bub, ink, () -> h.openSheet(new Cari(h)));
        roundIcon(right, R.drawable.ic_toggles, "r:cc", 76, bub, ink, h::openControl);
        roundIcon(right, R.drawable.ic_user, "r:me", 76, bub, ink, h::showProfiles);
        LayoutParams rl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); rl.topMargin = px(64); rl.rightMargin = px(96);
        addView(right, rl);

        int surface = light ? 0xF2FFFFFF : 0xCC1E1E22;
        if (!chans.isEmpty()) {
            LocalTv.Entry e = chans.get(0);
            FrameLayout hero = shot(e, 1142, 377, 36);
            hero.addView(shadeLR(0xE6000000, 0x00000000), new LayoutParams(-1, -1));
            TextView ey = tv(I18n.get(lang, hasRecent ? "tv.v2_continue" : "tv.v2_on_now").toUpperCase(Locale.ROOT), 21, 700, 0xCCFFFFFF);
            ey.setLetterSpacing(0.08f); hero.addView(ey, at(40, 150, 700, -1));
            TextView t = tv(title(e) + (title(e).equals(e.getName()) ? "" : " · " + e.getName()), 48, 700, 0xFFFFFFFF); hero.addView(t, at(40, 188, 820, -1));
            float pr = progress(e);
            View track = new View(h); track.setBackground(round(0x4DFFFFFF, 3)); hero.addView(track, at(40, 284, 520, 7));
            View fill = new View(h); fill.setBackground(round(0xFFFFFFFF, 3)); hero.addView(fill, at(40, 284, Math.max(8, 520 * pr), 7));
            TextView sub = tv(left(e) + e.getName(), 22, 500, 0xCCFFFFFF); hero.addView(sub, at(40, 312, 700, -1));
            addView(hero, at(96, 180, 1142, 377));
            TextView go = button(I18n.get(lang, hasRecent ? "tv.v2_resume" : "home.watch"), R.drawable.ic_play, 0xFF3E91FF, 0xFFFFFFFF, "r:go", () -> open(e));
            addView(go, at(936, 461, -1, 72));
            primary = go;
        }
        if (chans.size() > 1) {
            LocalTv.Entry e = chans.get(1);
            FrameLayout live = shot(e, 557, 211, 30);
            live.addView(shade(0x00000000, 0xB3000000), new LayoutParams(-1, -1));
            live.addView(liveBadge(), at(24, 22, -1, -1));
            TextView t = tv(title(e), 30, 700, 0xFFFFFFFF); live.addView(t, at(24, 150, 510, -1));
            live.setTag("r:live");
            focusable(live, 30, () -> open(e), null, true);
            addView(live, at(1267, 180, 557, 211));
        }
        FrameLayout info = panel(surface, 0, 30); addView(info, at(1267, 413, 557, 144));
        TextView w = iconLine(info, R.drawable.ic_cloud, 0xFF4F8DF5, 28, 34);
        TextView p = iconLine(info, R.drawable.ic_clock, 0xFF34A853, 28, 86);
        ticks.add(() -> {
            JSONObject cur = h.weatherNow();
            w.setText(cur == null ? Cfg.s(h, "city", R.string.city) : Math.round(cur.optDouble("temperature_2m")) + "° " + h.weatherText(cur.optInt("weather_code")));
            String pl = h.nextPrayerLine().replaceAll("\\s+", " ");
            p.setText(pl.isEmpty() ? fmt("EEEE") : pl + "  ·  " + h.nextPrayerCountdown());
        });

        TextView on = tv(I18n.get(lang, "tv.v2_on_now"), 30, 700, ink); addView(on, at(96, 596, -1, -1));
        for (int i = 0; i < Math.min(6, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout c = shot(e, 269, 151, 22);
            c.setTag("r:ch" + i);
            focusable(c, 22, () -> open(e), null, true);
            addView(c, at(96 + i * 291, 643, 269, 151));
            TextView l = tv(e.getName(), 22, 500, ink); addView(l, at(96 + i * 291, 806, 269, -1));
        }
        List<Home.App> apps = h.dock;
        int n = Math.min(5, apps.size());
        for (int i = 0; i <= n; i++) {
            final Home.App a = i == n ? null : apps.get(i);
            FrameLayout chip = panel(surface, 0, 26);
            ImageView iv = appImage(a, 70, 18);
            chip.addView(iv, at(22, 27, 70, 70));
            TextView l = tv(a == null ? I18n.get(lang, "tv.v2_all_apps") : a.label, 22, 600, light ? 0xFF15171C : 0xFFFFFFFF);
            l.setSingleLine(false); l.setMaxLines(2);
            chip.addView(l, at(108, 0, 150, 124)); l.setGravity(Gravity.CENTER_VERTICAL);
            chip.setTag(a == null ? "r:all" : "r:" + a.pkg);
            focusable(chip, 26, () -> { if (a == null) h.openPad(); else h.launch(a.launch, a, null); }, null, true);
            addView(chip, at(96 + i * 291, 876, 269, 124));
        }
    }

    // ------------------------------------------------------------------ Material 3 Expressive: tabs, a hero banner, shaped app icons, on-now cards

    private int heroAt;
    private final Runnable heroTurn = () -> { if (!isShown()) { postDelayed(this.heroTurn, 12_000); return; } heroAt++; materialHero(); }; // covered: wait, don't rebuild

    private FrameLayout matHero;

    private void material() {
        body = new FrameLayout(h); body.setClipChildren(false);
        addView(body, new LayoutParams(-1, -1));
        int primaryC = Ui.PRIMARY, onPrimary = Ui.ON_PRIMARY;
        LinearLayout tabs = new LinearLayout(h); tabs.setGravity(Gravity.CENTER_VERTICAL); tabs.setPadding(px(8), px(8), px(8), px(8));
        tabs.setBackground(round(0x33FFFFFF, 999));
        tab(tabs, I18n.get(lang, "tv.v2_for_you"), true, "t:home", null);
        tab(tabs, I18n.get(lang, "tv.mh_tab_media"), false, "t:live", () -> h.start(new Intent(h, LiveTv.class)));
        tab(tabs, I18n.get(lang, "tv.mh_tab_apps"), false, "t:apps", h::openPad);
        tab(tabs, I18n.get(lang, "tv.v2_library"), false, "t:lib", () -> h.openSheet(new Film(h)));
        body.addView(tabs, at(96, 52, -1, 80));
        LinearLayout right = new LinearLayout(h); right.setGravity(Gravity.CENTER_VERTICAL);
        if (!h.kids()) roundIcon(right, R.drawable.ic_search_cari, "t:find", 76, 0x33FFFFFF, 0xFFFFFFFF, () -> h.openSheet(new Cari(h)));
        roundIcon(right, R.drawable.ic_user, "t:me", 76, primaryC, onPrimary, h::showProfiles);
        TextView clock = tv("", 40, 700, 0xFFFFFFFF); clock.setPadding(px(22), 0, 0, 0); right.addView(clock);
        ticks.add(() -> clock.setText(h.clock.getText()));
        LayoutParams rl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); rl.topMargin = px(54); rl.rightMargin = px(96);
        body.addView(right, rl);

        matHero = new FrameLayout(h); matHero.setClipChildren(false);
        body.addView(matHero, at(96, 161, 1728, 468));
        heroAt = 0;
        materialHero();

        TextView mine = tv(I18n.get(lang, "tv.v2_your_apps"), 30, 700, 0xFFFFFFFF); body.addView(mine, at(96, 664, -1, -1));
        List<Home.App> apps = h.dock;
        int n = Math.min(7, apps.size());
        int[] shapes = {0, 1, 2, 0, 2, 3, 0, 1};
        int[] tones = {0xFF5B4A44, 0xFF6E5A50, 0xFF5E6150, 0xFF4F5B66, 0xFF6A4E58, 0xFF5D5F48, 0xFF4E5868, 0xFF5B4A44};
        for (int i = 0; i <= n; i++) {
            final Home.App a = i == n ? null : apps.get(i);
            int tone = a != null && !a.icon && a.banner != null ? Ui.average(a.banner) | 0xFF000000 : tones[i % tones.length]; // a banner sits whole on its own colour
            Shaped s = new Shaped(h, a == null ? 0 : shapes[i % shapes.length], tone, px(5), primaryC);
            if (a == null) { s.setImageResource(R.drawable.ic_layout_grid); s.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF)); s.setScaleType(ImageView.ScaleType.FIT_CENTER); s.setPadding(px(40), px(40), px(40), px(40)); }
            else if (a.icon) { s.setImageDrawable(a.banner); s.setScaleType(ImageView.ScaleType.FIT_CENTER); s.setPadding(px(26), px(26), px(26), px(26)); }
            else { s.setImageDrawable(a.banner); s.setScaleType(ImageView.ScaleType.FIT_CENTER); s.setPadding(px(14), px(14), px(14), px(14)); }
            s.setTag(a == null ? "t:all" : "t:" + a.pkg);
            s.setContentDescription(a == null ? I18n.get(lang, "tv.v2_all_apps") : a.label);
            focusable(s, -1, () -> { if (a == null) h.openPad(); else h.launch(a.launch, a, null); }, f -> { s.setRing(f); if (f) scrollBody(0); }, true);
            body.addView(s, at(96 + i * 221, 712, 132, 132));
            TextView l = tv(a == null ? I18n.get(lang, "tv.v2_all") : a.label, 22, 500, 0xE6FFFFFF); l.setGravity(Gravity.CENTER);
            body.addView(l, at(96 + i * 221 - 30, 860, 192, -1));
        }
        TextView on = tv(I18n.get(lang, "tv.v2_on_now"), 30, 700, 0xFFFFFFFF); body.addView(on, at(96, 912, -1, -1));
        for (int i = 0; i < Math.min(4, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout c = shot(e, 415, 234, 32);
            TextView nm = tv(e.getName(), 20, 600, 0xFFFFFFFF); nm.setPadding(px(14), px(6), px(14), px(6)); nm.setBackground(round(0x99000000, 999));
            c.addView(nm, at(18, 16, -1, -1));
            c.setTag("t:ch" + i);
            focusable(c, 32, () -> open(e), f -> { if (f) scrollBody(-260); }, true);
            body.addView(c, at(96 + i * 437, 958, 415, 234));
        }
    }

    private void materialHero() {
        if (matHero == null) return;
        removeCallbacks(heroTurn);
        int n = Math.min(4, chans.size());
        boolean had = matHero.findFocus() != null;
        matHero.removeAllViews();
        if (n == 0) return;
        LocalTv.Entry e = chans.get(heroAt % n);
        FrameLayout pic = shot(e, 1728, 468, 48);
        pic.addView(shadeLR(0xF21C1B1F, 0x001C1B1F), new LayoutParams(-1, -1));
        matHero.addView(pic, new LayoutParams(-1, -1));
        LinearLayout chip = new LinearLayout(h); chip.setGravity(Gravity.CENTER_VERTICAL); chip.setPadding(px(16), px(8), px(18), px(8));
        chip.setBackground(round(Ui.LIVE_BADGE, 999));
        View dot = new View(h); dot.setBackground(oval(0xFFFFFFFF)); chip.addView(dot, new LinearLayout.LayoutParams(px(12), px(12)));
        TextView ct = tv(I18n.get(lang, "tv.mh_live") + "  ·  " + category(e), 20, 700, 0xFFFFFFFF); ct.setPadding(px(10), 0, 0, 0); chip.addView(ct);
        matHero.addView(chip, at(54, 64, -1, -1));
        TextView t = tv(title(e), 84, 800, 0xFFFFFFFF); matHero.addView(t, at(54, 124, 1100, -1));
        TextView meta = tv(e.getName() + "  ·  " + left(e).replace("  ·  ", ""), 28, 500, 0xCCFFFFFF); matHero.addView(meta, at(54, 232, 1100, -1));
        TextView go = button(I18n.get(lang, "home.watch"), R.drawable.ic_play, Ui.PRIMARY, Ui.ON_PRIMARY, "t:go", () -> open(e));
        go.setOnFocusChangeListener(chain(go.getOnFocusChangeListener(), (v, f) -> { if (f) scrollBody(0); }));
        matHero.addView(go, at(54, 310, -1, 90));
        primary = go;
        ImageView info = Ui.icon(h, R.drawable.ic_info, 0, 0xFFFFFFFF); info.setPadding(px(22), px(22), px(22), px(22)); info.setContentDescription(I18n.get(lang, "tv.mh_details"));
        info.setTag("t:info");
        focusable(info, 999, () -> h.start(new Intent(h, Live.class)), f -> info.setBackground(f ? round(0x40FFFFFF, 999) : null), true);
        matHero.addView(info, at(330, 310, 90, 90));
        LinearLayout dots = new LinearLayout(h); dots.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) {
            View d = new View(h); boolean on = i == heroAt % n;
            d.setBackground(round(on ? 0xFFFFFFFF : 0x66FFFFFF, 999));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(on ? 54 : 16), px(16)); lp.setMarginStart(px(10)); dots.addView(d, lp);
        }
        matHero.addView(dots, at(1728 - 56 - 54 - 26 * (n - 1) - 40, 420, -1, -1));
        if (had) go.requestFocus();
        if (n > 1 && Ui.motion(h) > 0) postDelayed(heroTurn, 12_000);
    }

    private void scrollBody(float y) { if (body != null) body.animate().translationY(px(y)).setDuration(Ui.dur(h, Ui.MED)).start(); }

    // ------------------------------------------------------------------ Clean: clock and status, a hero card, the Game Day column, on-now cards

    private LinearLayout games;

    private void clean() {
        TextView clock = tv("", 92, 300, ink); addView(clock, at(96, 50, -1, -1));
        TextView date = tv("", 28, 600, ink); addView(date, at(340, 60, -1, -1));
        TextView status = tv("", 24, 500, ink2); addView(status, at(340, 100, 900, -1));
        ticks.add(() -> {
            clock.setText(h.clock.getText()); date.setText(fmt("EEEE, d MMMM"));
            JSONObject cur = h.weatherNow();
            String w = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "° " + h.weatherText(cur.optInt("weather_code"));
            String p = h.nextPrayerLine().replaceAll("\\s+", " ");
            status.setText(p.isEmpty() ? w : w.isEmpty() ? p : p + "  ·  " + w);
        });
        LinearLayout right = new LinearLayout(h); right.setGravity(Gravity.CENTER_VERTICAL);
        int pill = light ? 0x14000000 : 0x26FFFFFF;
        roundIcon(right, R.drawable.ic_toggles, "k:cc", 62, pill, ink, h::openControl);
        roundIcon(right, R.drawable.ic_user, "k:me", 62, pill, ink, h::showProfiles);
        TextView lib = tv(I18n.get(lang, "tv.v2_library"), 22, 600, ink);
        Drawable bi = h.getDrawable(R.drawable.ic_layout_grid).mutate(); bi.setTint(ink); bi.setBounds(0, 0, px(24), px(24));
        lib.setCompoundDrawablesRelative(bi, null, null, null); lib.setCompoundDrawablePadding(px(10));
        lib.setPadding(px(22), 0, px(24), 0); lib.setGravity(Gravity.CENTER_VERTICAL); lib.setBackground(round(pill, 999));
        lib.setTag("k:lib");
        focusable(lib, 999, h::openPad, null, true);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, px(62)); ll.setMarginStart(px(14)); right.addView(lib, ll);
        if (!h.kids()) roundIcon(right, R.drawable.ic_settings, "k:set", 62, pill, ink, () -> h.openSheet(new Pengaturan(h)));
        LayoutParams rl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); rl.topMargin = px(56); rl.rightMargin = px(96);
        addView(right, rl);

        boolean sports = Cfg.p(h).getBoolean("clean_sports", true) && !h.kids() && !"gameoff".equals(Variant.of(h, look)) && !"kids".equals(Variant.of(h, look));
        float heroW = sports ? 1140 : 1728;
        if (!chans.isEmpty()) {
            LocalTv.Entry e = chans.get(0);
            FrameLayout hero = shot(e, heroW, 557, 26);
            hero.addView(shade(0x00000000, 0xD9000000), new LayoutParams(-1, -1));
            TextView k = tv((I18n.get(lang, "tv.mh_live") + "  ·  " + category(e)).toUpperCase(Locale.ROOT), 22, 700, 0xFFFF5A4E);
            k.setLetterSpacing(0.14f); k.setShadowLayer(px(10), 0, 0, 0xB3000000); hero.addView(k, at(40, 362, 900, -1));
            TextView t = tv(title(e), 74, 500, 0xFFFFFFFF); hero.addView(t, at(40, 400, heroW - 360, -1));
            TextView sub = tv(left(e) + e.getName(), 24, 500, 0xB3FFFFFF); hero.addView(sub, at(40, 494, heroW - 360, -1));
            addView(hero, at(96, 168, heroW, 557));
            TextView go = button(I18n.get(lang, "home.watch"), R.drawable.ic_play, 0xFFFFFFFF, 0xFF15171C, "k:go", () -> open(e));
            addView(go, at(96 + heroW - 300, 636, -1, 70));
            primary = go;
        }
        if (sports) {
            TextView gd = tv(I18n.get(lang, "tv.v2_game_day").toUpperCase(Locale.ROOT), 24, 700, 0xFFFF5A4E); gd.setLetterSpacing(0.16f);
            addView(gd, at(1277, 172, 547, -1));
            games = new LinearLayout(h); games.setOrientation(LinearLayout.VERTICAL);
            addView(games, at(1277, 216, 547, 512));
            fillGames(Sports.cached(h));
            Sports.refresh(h, false, () -> { if (h.isDestroyed() || h.first != this) return; fillGames(Sports.cached(h)); }, h.ui);
        }
        TextView on = tv(I18n.get(lang, "tv.v2_on_now"), 26, 600, ink); addView(on, at(96, 770, -1, -1));
        for (int i = 0; i < Math.min(5, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout c = shot(e, 326, 168, 20);
            c.addView(shade(0x00000000, 0x99000000), new LayoutParams(-1, -1));
            TextView nm = tv(String.format(Locale.ROOT, "%02d  %s", i + 1, e.getName()), 22, 600, 0xFFFFFFFF); c.addView(nm, at(18, 124, 290, -1));
            c.setTag("k:ch" + i);
            focusable(c, 20, () -> open(e), null, true);
            addView(c, at(96 + i * 351, 816, 326, 168));
        }
    }

    private void fillGames(List<Sports.Game> list) {
        if (games == null) return;
        games.removeAllViews();
        int surface = light ? 0xE6FFFFFF : 0x8C141418; // dark glass: the rows stay legible over a bright sky
        if (list.isEmpty()) {
            TextView none = tv(I18n.get(lang, "tv.v2_no_games"), 24, 500, ink2); games.addView(none);
            return;
        }
        SimpleDateFormat hm = new SimpleDateFormat("HH.mm", Locale.ROOT); hm.setTimeZone(Prayer.tz(h));
        for (int i = 0; i < Math.min(4, list.size()); i++) {
            Sports.Game g = list.get(i);
            FrameLayout row = panel(surface, 0, 20);
            boolean teams = !g.home.isEmpty() && !g.away.isEmpty();
            String mid = g.done && !g.homeScore.isEmpty() ? g.homeScore + " – " + g.awayScore : hm.format(new Date(g.at));
            TextView a = tv(teams ? g.home : g.event, 24, 600, ink); row.addView(a, at(22, 20, teams ? 190 : 500, -1));
            if (teams) {
                TextView m = tv(mid, 28, 700, ink); m.setGravity(Gravity.CENTER); row.addView(m, at(190, 16, 160, -1));
                TextView b = tv(g.away, 24, 600, ink); b.setGravity(Gravity.END); row.addView(b, at(350, 20, 175, -1));
            }
            TextView s = tv((g.done ? I18n.get(lang, "tv.sport_result") + " · " : "") + g.league, 20, 500, ink2); row.addView(s, at(22, 64, 500, -1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(112)); if (i > 0) lp.topMargin = px(16);
            games.addView(row, lp);
        }
    }

    // ------------------------------------------------------------------ Classic 2013: a poster shelf over a grid of glossy tiles

    private void klasik() {
        TextView brand = tv("ONCE Live", 34, 600, 0xFFFFFFFF); addView(brand, at(96, 58, -1, -1));
        TextView picks = tv(I18n.get(lang, "tv.v2_picks"), 26, 400, 0x99FFFFFF); addView(picks, at(300, 64, -1, -1));
        TextView clock = tv("", 44, 300, 0xFFFFFFFF); LayoutParams cl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); cl.topMargin = px(50); cl.rightMargin = px(96);
        addView(clock, cl);
        ticks.add(() -> clock.setText(h.clock.getText()));

        List<Trending.Video> posters = h.posters();
        int n = posters.isEmpty() ? Math.min(5, chans.size()) : Math.min(5, posters.size());
        for (int i = 0; i < n; i++) {
            final int idx = i;
            float x = 132 + i * 346;
            View card, mirror;
            if (!posters.isEmpty()) {
                ImageView im = new ImageView(h); im.setScaleType(ImageView.ScaleType.CENTER_CROP); im.setBackgroundColor(0xFF2C2C2E);
                h.loadPoster(im, posters.get(i).thumb, px(233));
                ImageView rf = new ImageView(h); rf.setScaleType(ImageView.ScaleType.CENTER_CROP);
                h.loadPoster(rf, posters.get(i).thumb, px(233));
                card = im; mirror = rf;
            } else {
                card = shot(chans.get(i), 233, 348, 4);
                mirror = shot(chans.get(i), 233, 348, 4);
            }
            card.setTag("p:" + i);
            final LocalTv.Entry ch = posters.isEmpty() ? chans.get(i) : null;
            focusable(card, 4, () -> { if (ch != null) open(ch); else h.openPoster(idx); }, null, true);
            FrameLayout clip = new FrameLayout(h); clip.setClipChildren(true);
            mirror.setScaleY(-1f); mirror.setAlpha(0.18f);
            clip.addView(mirror, new LayoutParams(px(233), px(348)));
            mirror.setTranslationY(0);
            addView(clip, at(x, 474, 233, 70));
            addView(card, at(x, 120, 233, 348));
            if (primary == null) primary = card;
        }
        View floor = new View(h); floor.setBackgroundColor(0x1FFFFFFF); addView(floor, at(96, 512, 1728, 2));

        List<Home.App> apps = h.dock;
        boolean more = apps.size() > 10; // ten tiles: the tenth opens every app when there are more
        int count = Math.min(10, apps.size());
        for (int i = 0; i < count; i++) {
            final Home.App a = more && i == 9 ? null : apps.get(i);
            float x = 96 + (i % 5) * 346, y = 578 + (i / 5) * 226;
            FrameLayout tile = new FrameLayout(h);
            int bg = a == null ? 0xFF4A4D55 : a.banner == null ? 0xFF2C2C2E : Ui.average(a.banner) | 0xFF000000;
            tile.setBackground(round(bg, 10)); Ui.clip(tile, px(10));
            ImageView iv = appImage(a, 307, 0);
            iv.setScaleType(a != null && !a.icon ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_INSIDE);
            if (a == null || a.icon) iv.setPadding(px(110), px(36), px(110), px(36));
            tile.addView(iv, new LayoutParams(-1, -1));
            View gloss = new View(h); gloss.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x40FFFFFF, 0x0AFFFFFF}));
            tile.addView(gloss, new LayoutParams(-1, px(79)));
            tile.setTag(a == null ? "g:all" : "g:" + a.pkg);
            focusable(tile, 10, () -> { if (a == null) h.openPad(); else h.launch(a.launch, a, null); }, null, true);
            addView(tile, at(x, y, 307, 158));
            TextView l = tv(a == null ? I18n.get(lang, "tv.v2_all_apps") : a.label, 24, 600, 0xFFFFFFFF); l.setGravity(Gravity.CENTER);
            addView(l, at(x, y + 170, 307, -1));
            if (primary == null) primary = tile;
        }
    }

    // ================================================================== v1: each look's calm Home (content first off)

    /** A glyph for an app in the look's own language: the brand glyph, else the app's own picture. */
    private ImageView glyphFor(Home.App a, int tint, float pad) {
        ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ThemeArt.Brand b = ThemeArt.on(h) ? ThemeArt.brand(a) : null;
        if (a == null) { iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(tint)); }
        else if (b != null) { iv.setImageResource(b.glyph); iv.setImageTintList(android.content.res.ColorStateList.valueOf(tint)); }
        else { iv.setImageDrawable(a.banner); iv.setPadding(px(pad), px(pad), px(pad), px(pad)); }
        return iv;
    }

    private void launch(Home.App a) { if (a == null) h.openPad(); else h.launch(a.launch, a, null); }

    private String appLabel(Home.App a) { return a == null ? I18n.get(lang, "tv.v2_all_apps") : a.label; }

    private String weatherLine() {
        JSONObject cur = h.weatherNow();
        return cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "° " + h.weatherText(cur.optInt("weather_code"));
    }

    // ------------------------------------------------------------------ Mac v1: menu bar, desktop widgets, the Dock

    private void macV1() {
        int glass = dark ? 0x661C1C1E : 0x47FFFFFF;
        LinearLayout bar = new LinearLayout(h); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(dark ? 0x66000000 : 0x38FFFFFF);
        bar.setPadding(px(24), 0, px(40), 0);
        bar.addView(tv("ONCE", 22, 800, 0xFFFFFFFF));
        menu(bar, I18n.get(lang, "tv.mh_tab_apps"), "m:apps", h::openPad);
        menu(bar, I18n.get(lang, "tv.mh_tab_media"), "m:live", () -> h.start(new Intent(h, LiveTv.class)));
        menu(bar, I18n.get(lang, "tv.mh_tab_schedule"), "m:guide", () -> h.start(new Intent(h, Live.class)));
        if (!h.kids()) menu(bar, I18n.get(lang, "tv.v2_settings"), "m:set", () -> h.openSheet(new Pengaturan(h)));
        bar.addView(new View(h), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(Ui.icon(h, R.drawable.ic_wifi, 0, 0xFFFFFFFF), new LinearLayout.LayoutParams(px(24), px(24)));
        if (!h.kids()) roundIcon(bar, R.drawable.ic_search_cari, "m:find", 48, 0, 0xFFFFFFFF, () -> h.openSheet(new Cari(h)));
        roundIcon(bar, R.drawable.ic_toggles, "m:cc", 48, 0, 0xFFFFFFFF, h::openControl);
        TextView when = tv("", 22, 600, 0xFFFFFFFF); when.setPadding(px(24), 0, 0, 0); bar.addView(when);
        ticks.add(() -> when.setText(fmt("EEE d MMM") + "  " + h.clock.getText()));
        addView(bar, at(0, 0, 1920, 52));

        FrameLayout w1 = panel(glass, 0x26FFFFFF, 26); addView(w1, at(40, 80, 350, 170));
        w1.addView(tv(Cfg.s(h, "city", R.string.city), 22, 600, 0xFFFFFFFF), at(22, 16, 260, -1));
        ImageView wi = Ui.icon(h, R.drawable.ic_cloud, 0, 0xFFFFFFFF); w1.addView(wi, at(290, 22, 36, 36));
        TextView temp = tv("", 60, 300, 0xFFFFFFFF); w1.addView(temp, at(20, 42, 260, -1));
        TextView wsub = tv("", 20, 500, 0xFFFFFFFF); w1.addView(wsub, at(22, 128, 310, -1));
        ticks.add(() -> {
            JSONObject cur = h.weatherNow();
            if (cur == null) { temp.setText("—"); wsub.setText(""); return; }
            temp.setText(Math.round(cur.optDouble("temperature_2m")) + "°");
            wi.setImageResource(Weather.icon(cur.optInt("weather_code"), cur.optInt("is_day", 1) == 1));
            wsub.setText(h.weatherText(cur.optInt("weather_code")) + hiLo());
        });
        FrameLayout w2 = panel(glass, 0x26FFFFFF, 26); addView(w2, at(410, 80, 170, 170));
        TextView wd = tv("", 20, 700, 0xFFFF453A); w2.addView(wd, at(20, 16, 140, -1));
        TextView day = tv("", 72, 300, 0xFFFFFFFF); w2.addView(day, at(18, 40, 140, -1));
        TextView pl = tv("", 20, 500, 0xFFFFFFFF); w2.addView(pl, at(20, 130, 140, -1));
        ticks.add(() -> { wd.setText(fmt("EEEE").toUpperCase(Locale.ROOT)); day.setText(fmt("d")); String[] p = prayer(); pl.setText((p[0] + " " + p[1]).trim()); });
        FrameLayout w3 = panel(glass, 0x26FFFFFF, 26); addView(w3, at(40, 270, 170, 170));
        View dial = new View(h); dial.setBackground(oval(0x1FFFFFFF)); w3.addView(dial, at(25, 25, 120, 120));
        TextView pt = tv("", 30, 600, 0xFF7CE3A1); pt.setGravity(Gravity.CENTER); w3.addView(pt, at(0, 58, 170, -1));
        TextView pc = tv("", 20, 500, 0xFFFFFFFF); pc.setGravity(Gravity.CENTER); w3.addView(pc, at(0, 96, 170, -1));
        ticks.add(() -> { pt.setText(prayer()[1]); pc.setText(h.nextPrayerCountdown()); });
        FrameLayout w4 = panel(glass, 0x26FFFFFF, 26); addView(w4, at(230, 270, 350, 170));
        View art = new View(h); art.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF4ADE80, 0xFF16A34A})); Ui.clip(art, px(14));
        w4.addView(art, at(20, 20, 80, 80));
        w4.addView(Ui.icon(h, R.drawable.ic_music, 0, 0xFFFFFFFF), at(42, 42, 36, 36));
        JSONObject media = h.phoneMedia();
        w4.addView(tv(media == null ? I18n.get(lang, "tv.v1_playing") : media.optString("title"), 22, 600, 0xFFFFFFFF), at(116, 24, 214, -1));
        w4.addView(tv(media == null ? "—" : media.optString("artist"), 20, 400, 0xBFFFFFFF), at(116, 56, 214, -1));
        View track = new View(h); track.setBackground(round(0x4DFFFFFF, 3)); w4.addView(track, at(20, 128, 310, 6));
        if (media != null) { View fill = new View(h); fill.setBackground(round(0xFFFFFFFF, 3)); w4.addView(fill, at(20, 128, 120, 6)); }

        FrameLayout on = panel(glass, 0x26FFFFFF, 26); addView(on, at(40, 460, 540, 330));
        on.addView(tv(I18n.get(lang, "tv.v2_on_now"), 22, 700, 0xFFFFFFFF), at(22, 18, 400, -1));
        for (int i = 0; i < Math.min(5, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout row = new FrameLayout(h);
            row.addView(tv(e.getName(), 22, 600, 0xFFFFFFFF), at(12, 10, 150, -1));
            row.addView(tv(title(e).equals(e.getName()) ? category(e) : title(e), 20, 400, 0xCCFFFFFF), at(170, 11, 330, -1));
            row.setTag("m:ch" + i);
            focusable(row, -1, () -> open(e), f -> row.setBackground(f ? round(0xFF0A84FF, 10) : null), false);
            on.addView(row, at(10, 52 + i * 52, 520, 48));
            if (i > 0) { View d = new View(h); d.setBackgroundColor(0x2EFFFFFF); on.addView(d, at(22, 50 + i * 52, 496, 1)); }
        }

        List<Home.App> apps = h.dock;
        int n = Math.min(apps.size(), 8), icon = 92, gap = 14, pad = 34;
        float dw = (n + 1) * icon + n * gap + 2 * pad, dx = (1920 - dw) / 2f;
        View band = new View(h); band.setBackground(box(dark ? 0xB81C1C1E : 0x3DFFFFFF, 0x40FFFFFF, 1, 30));
        addView(band, at(dx, 952, dw, 116));
        TextView tip = tv("", 22, 500, 0xFFFFFFFF); tip.setPadding(px(22), px(10), px(22), px(10)); tip.setBackground(round(0xD92A2A2C, 12)); tip.setAlpha(0f);
        addView(tip, at(0, 0, -1, -1));
        for (int i = 0; i <= n; i++) {
            final Home.App a = i == n ? null : apps.get(i);
            ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (a != null) iv.setImageDrawable(a.banner);
            else { iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF)); iv.setPadding(px(24), px(24), px(24), px(24)); iv.setBackground(round(0xFF5E5CE6, 21)); }
            float x = dx + pad + i * (icon + gap), y = 964;
            iv.setTag(a == null ? "d:all" : "d:" + a.pkg);
            String label = appLabel(a); iv.setContentDescription(label);
            iv.setPivotY(px(icon)); iv.setPivotX(px(icon / 2f));
            iv.setFocusable(true); iv.setClickable(true);
            iv.setOnClickListener(v -> launch(a));
            iv.setOnFocusChangeListener((v, f) -> { // the Dock magnifies the focused icon upwards, with its name above it
                if (f) last = v;
                v.setForeground(f ? ring(0xFFFFFFFF, 3, 21) : null); // the white focus ring, on top of the magnification
                v.animate().scaleX(f ? 1.39f : 1f).scaleY(f ? 1.39f : 1f).setDuration(Ui.dur(h, Ui.FAST)).start();
                if (!f) { tip.animate().alpha(0f).setDuration(Ui.dur(h, Ui.FAST)).start(); return; }
                v.bringToFront(); tip.bringToFront();
                tip.setText(label); tip.measure(0, 0);
                tip.setTranslationX(px(x + icon / 2f) - tip.getMeasuredWidth() / 2f); tip.setTranslationY(px(848));
                tip.animate().alpha(1f).setDuration(Ui.dur(h, Ui.FAST)).start();
            });
            addView(iv, at(x, y, icon, icon));
            if (a != null && a.pkg.equals(LiveTv.PKG) && primary == null) primary = iv;
        }
        if (primary == null) primary = findViewWithTag("d:all");
    }

    // ------------------------------------------------------------------ Ringkas v1 (One UI): big clock, channel cards, squircle apps, widgets

    private void ringkasV1() {
        String v = Variant.of(h, look);
        boolean colourful = "colourful".equals(v);
        int card = light ? 0xFFFFFFFF : 0xFF1E2128, sub = light ? 0xFF5B6170 : 0xFFA9B0BD, title = light ? 0xFF111318 : 0xFFFFFFFF;
        int[] pastel = {0xFFFFE3D3, 0xFFE6DEFF, 0xFFD8F3E6, 0xFFFFF1C9, 0xFFDDEBFF, 0xFFFFDDE8, 0xFFE3F4FF};
        TextView clock = tv("", 150, 700, title); addView(clock, at(96, 40, -1, -1));
        TextView date = tv("", 32, 600, sub); addView(date, at(104, 222, 1200, -1));
        ticks.add(() -> { clock.setText(h.clock.getText()); String w = weatherLine(); date.setText(fmt("EEEE, d MMMM") + (w.isEmpty() ? "" : "  ·  " + w)); });
        LinearLayout right = new LinearLayout(h); right.setGravity(Gravity.CENTER_VERTICAL);
        int bub = light ? 0xFFFFFFFF : 0xFF2A2E37;
        roundIcon(right, R.drawable.ic_toggles, "r:cc", 80, bub, title, h::openControl);
        if (!h.kids()) roundIcon(right, R.drawable.ic_search_cari, "r:find", 80, bub, title, () -> h.openSheet(new Cari(h)));
        roundIcon(right, R.drawable.ic_user, "r:me", 80, bub, title, h::showProfiles);
        LayoutParams rl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); rl.topMargin = px(60); rl.rightMargin = px(80);
        addView(right, rl);

        addView(tv(I18n.get(lang, "tv.v2_on_now"), 28, 800, title), at(96, 296, -1, -1));
        for (int i = 0; i < Math.min(7, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout c = panel(colourful ? pastel[i % pastel.length] : card, 0, 28);
            int tone = Tile.blend(0xFF000000 | (e.getName().hashCode() & 0x00FFFFFF), 0xFF3E7BFA, 0.35f);
            FrameLayout logo = new FrameLayout(h); logo.setBackground(round(tone, 16)); Ui.clip(logo, px(16));
            ImageView li = new ImageView(h); li.setScaleType(ImageView.ScaleType.FIT_CENTER);
            TextView fb = tv("", 26, 800, 0xFFFFFFFF); fb.setGravity(Gravity.CENTER);
            logo.addView(fb, new LayoutParams(-1, -1)); logo.addView(li, new LayoutParams(px(120), px(44), Gravity.CENTER));
            Ui.bindLogo(e.getChannel().getLogo(), li, fb, e.getName());
            c.addView(logo, at(20, 20, 186, 60));
            c.addView(tv(title(e).equals(e.getName()) ? category(e) : title(e), 18, 600, colourful ? 0xFF5B6170 : sub), at(20, 90, 186, -1));
            c.setTag("r:ch" + i);
            focusable(c, 28, () -> open(e), null, true);
            addView(c, at(96 + i * 250, 340, 226, 130));
        }

        List<Home.App> apps = h.dock;
        int n = Math.min(6, apps.size());
        for (int i = 0; i <= n; i++) {
            final Home.App a = i == n ? null : apps.get(i);
            float x = 120 + i * 250;
            FrameLayout slot = new FrameLayout(h);
            ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (a != null) iv.setImageDrawable(a.banner);
            else { iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF)); iv.setPadding(px(32), px(32), px(32), px(32)); iv.setBackground(round(0xFF8E8E93, 38)); }
            slot.addView(iv, new LayoutParams(px(128), px(128), Gravity.CENTER));
            slot.setTag(a == null ? "r:all" : "r:" + a.pkg);
            slot.setContentDescription(appLabel(a));
            TextView l = tv(appLabel(a), 24, 600, title); l.setGravity(Gravity.CENTER);
            focusable(slot, -1, () -> launch(a), f -> { slot.setForeground(f ? ring(0xFF3E7BFA, 6, 46) : null); l.setTypeface(Ui.font(h, f ? 800 : 600)); }, true);
            addView(slot, at(x - 10, 520, 148, 148));
            addView(l, at(x - 30, 672, 188, -1));
            if (primary == null) primary = slot;
        }
        if (colourful) return; // Colourful: pastel cards, no widgets

        String[][] w = new String[4][];
        int[] icons = {R.drawable.ic_cloud, R.drawable.ic_clock, R.drawable.ic_calendar, R.drawable.ic_music};
        TextView[] big = new TextView[4], small = new TextView[4], head = new TextView[4];
        for (int i = 0; i < 4; i++) {
            FrameLayout c = panel(card, 0, 40); addView(c, at(96 + i * 436, 770, 412, 230));
            View ic = new View(h); ic.setBackground(oval(0x1F3E7BFA)); c.addView(ic, at(28, 28, 64, 64));
            c.addView(Ui.icon(h, icons[i], 0, 0xFF3E7BFA), at(44, 44, 32, 32));
            head[i] = tv("", 26, 700, sub); c.addView(head[i], at(108, 40, 280, -1));
            big[i] = tv("", 52, 800, title); c.addView(big[i], at(28, 112, 360, -1));
            small[i] = tv("", 24, 600, sub); c.addView(small[i], at(30, 178, 360, -1));
        }
        JSONObject media = h.phoneMedia();
        LocalTv.Entry first = chans.isEmpty() ? null : chans.get(0);
        ticks.add(() -> {
            JSONObject cur = h.weatherNow();
            head[0].setText(I18n.get(lang, "tv.v1_weather"));
            big[0].setText(cur == null ? "—" : weatherLine());
            small[0].setText(hiLo().replace("  ·  ", ""));
            String[] p = prayer();
            head[1].setText(p[0]); big[1].setText(p[1]); small[1].setText(h.nextPrayerCountdown());
            head[2].setText(I18n.get(lang, "tv.v1_calendar")); big[2].setText(fmt("d")); small[2].setText(fmt("EEEE, MMMM"));
            if (media != null) { head[3].setText(I18n.get(lang, "tv.v1_playing")); big[3].setText(media.optString("title")); small[3].setText(media.optString("artist")); }
            else if (first != null) { head[3].setText(I18n.get(lang, "tv.v2_on_now")); big[3].setText(title(first)); small[3].setText(first.getName()); }
            else { head[3].setText(I18n.get(lang, "tv.v1_playing")); big[3].setText("—"); small[3].setText(""); }
        });
    }

    // ------------------------------------------------------------------ Material 3 Expressive v1: a tonal clock card, mixed-shape apps, a nav pill

    /** Material tonal palette per variation: bg, card, surface2, surface3, primary, onPrimary, tertiary, onTertiary, accent, onAccent, text, text2, secondary. */
    private int[] matPalette() {
        switch (Variant.of(h, look)) {
            case "teal": return new int[]{0xFF0F1917, 0xFF1A2624, 0xFF223230, 0xFF2C3D3A, 0xFF80D5C8, 0xFF003731, 0xFF3B4A27, 0xFFC3D7A3, 0xFF1F5F57, 0xFFB8F0E6, 0xFFDCE5E2, 0xFFBEC9C6, 0xFF32504B};
            case "mono": return new int[]{0xFF141414, 0xFF1F1F1F, 0xFF2A2A2A, 0xFF343434, 0xFFE3E3E3, 0xFF1A1A1A, 0xFF3A3A3A, 0xFFD0D0D0, 0xFF4A4A4A, 0xFFF0F0F0, 0xFFEDEDED, 0xFFBDBDBD, 0xFF4A4A4A};
            case "contrast": return new int[]{0xFF000000, 0xFF121212, 0xFF1E1E1E, 0xFF2A2A2A, 0xFFFFE082, 0xFF000000, 0xFF2E2E2E, 0xFFFFFFFF, 0xFF3A3A3A, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE0E0E0, 0xFF3A3A3A};
            default: return new int[]{0xFF1C1412, 0xFF271D1A, 0xFF322825, 0xFF3D322F, 0xFFFFB59D, 0xFF5C1A00, 0xFF4E4A1F, 0xFFD1C78F, 0xFF7E2C0D, 0xFFFFDBD0, 0xFFF1DFDA, 0xFFD8C2BC, 0xFF5D4037};
        }
    }

    private void materialV1() {
        int[] m = matPalette();
        int card = m[1], s2 = m[2], s3 = m[3], pri = m[4], onPri = m[5], ter = m[6], onTer = m[7], acc = m[8], onAcc = m[9], text = m[10], text2 = m[11], sec = m[12];
        boolean mine = "mine".equals(Hero.wallPick(h)) && Hero.hasMine(h);
        if (!mine) { // the draft's soft tonal shapes on the flat surface (a photo of the user's own replaces them)
            Shaped star = new Shaped(h, 1, ter, 0, 0); star.setAlpha(0.4f); star.setFocusable(false); addView(star, at(-180, -200, 520, 520));
            View circle = new View(h); circle.setBackground(oval(acc)); circle.setAlpha(0.35f); addView(circle, at(1350, 620, 900, 900));
        }
        FrameLayout hero = panel(card, 0, 64); addView(hero, at(96, 96, 740, 888));
        TextView greet = tv("", 40, 500, text2); hero.addView(greet, at(56, 64, 640, -1));
        TextView clock = tv("", 220, 800, pri); hero.addView(clock, at(48, 108, 680, -1));
        TextView date = tv("", 44, 600, text); hero.addView(date, at(56, 380, 640, -1));
        FrameLayout wx = panel(acc, 0, 48); hero.addView(wx, at(56, 470, 300, 150));
        ImageView wi = Ui.icon(h, R.drawable.ic_cloud, 0, onAcc); wx.addView(wi, at(32, 34, 48, 48));
        TextView temp = tv("", 72, 700, onAcc); wx.addView(temp, at(100, 22, 190, -1));
        TextView cond = tv("", 26, 500, onAcc); wx.addView(cond, at(104, 104, 190, -1));
        FrameLayout pr = panel(ter, 0, 75); hero.addView(pr, at(380, 470, 304, 150));
        TextView pn = tv("", 28, 600, onTer); pr.addView(pn, at(40, 30, 240, -1));
        TextView pt = tv("", 56, 800, onTer); pr.addView(pt, at(40, 66, 240, -1));
        ticks.add(() -> {
            greet.setText(h.greeting.getText());
            clock.setText(h.clock.getText().toString().replace('.', ':'));
            date.setText(fmt("EEEE, d MMMM"));
            JSONObject cur = h.weatherNow();
            temp.setText(cur == null ? "—" : Math.round(cur.optDouble("temperature_2m")) + "°");
            cond.setText(cur == null ? "" : h.weatherText(cur.optInt("weather_code")));
            if (cur != null) wi.setImageResource(Weather.icon(cur.optInt("weather_code"), cur.optInt("is_day", 1) == 1));
            String[] p = prayer(); pn.setText(p[0]); pt.setText(p[1]);
        });
        FrameLayout strip = panel(s2, 0, 40); hero.addView(strip, at(56, 660, 628, 172));
        strip.addView(tv(I18n.get(lang, "tv.v2_on_now"), 26, 600, text2), at(28, 22, 500, -1));
        for (int i = 0; i < Math.min(4, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            TextView chip = tv(e.getName(), 24, 700, i == 0 ? onPri : text); chip.setGravity(Gravity.CENTER);
            chip.setBackground(round(i == 0 ? pri : s3, 38)); chip.setPadding(px(10), 0, px(10), 0);
            chip.setTag("t:ch" + i);
            focusable(chip, 38, () -> open(e), null, true);
            strip.addView(chip, at(28 + i * 148, 70, 132, 76));
        }

        addView(tv(I18n.get(lang, "tv.v2_for_you"), 40, 700, text), at(900, 110, -1, -1));
        List<Home.App> apps = h.dock;
        Home.App a0 = apps.size() > 0 ? apps.get(0) : null;
        if (a0 != null) { // the focused-size pill: the first app, big
            FrameLayout pill = panel(pri, 0, 130);
            View ib = new View(h); ib.setBackground(oval(onPri)); pill.addView(ib, at(30, 30, 200, 200));
            pill.addView(glyphFor(a0, pri, 30), at(82, 82, 96, 96));
            pill.addView(tv(a0.label, a0.label.length() > 8 ? 46 : 64, 800, onPri), at(260, a0.label.length() > 8 ? 86 : 72, 320, -1));
            pill.addView(tv(I18n.get(lang, "tv.v1_open_hint"), 24, 500, onPri), at(262, 152, 320, -1));
            pill.setTag("t:" + a0.pkg); pill.setContentDescription(a0.label);
            focusable(pill, 130, () -> launch(a0), null, true);
            addView(pill, at(900, 186, 600, 260));
            primary = pill;
        }
        if (apps.size() > 1) { // a big circle
            Home.App a = apps.get(1);
            FrameLayout c = new FrameLayout(h); c.setBackground(oval(sec));
            c.addView(glyphFor(a, onAcc, 10), at(86, 70, 88, 88));
            TextView l = tv(a.label, 28, 700, onAcc); l.setGravity(Gravity.CENTER); c.addView(l, at(20, 180, 220, -1));
            c.setTag("t:" + a.pkg); c.setContentDescription(a.label);
            focusable(c, 130, () -> launch(a), null, true);
            addView(c, at(1540, 186, 260, 260));
        }
        if (apps.size() > 2) { // a cookie star
            Home.App a = apps.get(2);
            FrameLayout c = new FrameLayout(h);
            Shaped s = new Shaped(h, 1, ter, px(5), 0xFFFFFFFF); s.setFocusable(false);
            c.addView(s, new LayoutParams(-1, -1));
            c.addView(glyphFor(a, onTer, 10), at(85, 64, 80, 80));
            TextView l = tv(a.label, 28, 700, onTer); l.setGravity(Gravity.CENTER); c.addView(l, at(20, 160, 210, -1));
            c.setTag("t:" + a.pkg); c.setContentDescription(a.label);
            focusable(c, -1, () -> launch(a), f -> s.setRing(f), true);
            addView(c, at(900, 486, 250, 250));
        }
        for (int i = 0; i < 4; i++) { // four small shapes, squircle and circle in turn
            if (apps.size() <= 3 + i) break;
            Home.App a = apps.get(3 + i);
            float x = 1190 + i * 160;
            FrameLayout c = new FrameLayout(h); c.setBackground(round(i % 2 == 0 ? s3 : s2, i % 2 == 0 ? 44 : 70));
            c.addView(glyphFor(a, text, 6), at(40, 40, 60, 60));
            c.setTag("t:" + a.pkg); c.setContentDescription(a.label);
            focusable(c, i % 2 == 0 ? 44 : 70, () -> launch(a), null, true);
            addView(c, at(x, 486, 140, 140));
            TextView l = tv(a.label, 22, 600, text2); l.setGravity(Gravity.CENTER); addView(l, at(x - 10, 640, 160, -1));
        }
        FrameLayout all = panel(s2, 0, 55);
        ImageView gi = Ui.icon(h, R.drawable.ic_layout_grid, 0, pri); all.addView(gi, at(40, 31, 48, 48));
        all.addView(tv(I18n.get(lang, "tv.v2_all_apps"), 40, 700, text), at(110, 30, 460, -1));
        all.setTag("t:all"); focusable(all, 55, h::openPad, null, true);
        addView(all, at(1190, 700, 610, 110));

        LinearLayout nav = new LinearLayout(h); nav.setGravity(Gravity.CENTER_VERTICAL); nav.setPadding(px(16), 0, px(16), 0);
        nav.setBackground(round(s2, 48));
        navItem(nav, R.drawable.ic_house, I18n.get(lang, "tv.mh_tab_home"), true, sec, text, "t:home", () -> focusFirst());
        navItem(nav, R.drawable.ic_tv, I18n.get(lang, "tv.mh_tab_media"), false, sec, text, "t:live", () -> h.start(new Intent(h, LiveTv.class)));
        navItem(nav, R.drawable.ic_layout_grid, I18n.get(lang, "tv.mh_tab_apps"), false, sec, text, "t:apps", h::openPad);
        if (!h.kids()) navItem(nav, R.drawable.ic_settings, I18n.get(lang, "tv.v2_settings"), false, sec, text, "t:set", () -> h.openSheet(new Pengaturan(h)));
        addView(nav, at(900, 880, 900, 96));
    }

    private void navItem(LinearLayout nav, int icon, String label, boolean on, int sel, int ink, String tag, Runnable click) {
        LinearLayout it = new LinearLayout(h); it.setGravity(Gravity.CENTER);
        it.addView(Ui.icon(h, icon, 0, ink), new LinearLayout.LayoutParams(px(32), px(32)));
        TextView t = tv(label, 26, on ? 700 : 500, ink); t.setPadding(px(12), 0, 0, 0); it.addView(t);
        it.setBackground(on ? round(sel, 36) : null);
        it.setTag(tag);
        focusable(it, 36, click, null, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(72), 1); if (nav.getChildCount() > 0) lp.setMarginStart(px(16));
        nav.addView(it, lp);
    }

    private Drawable ring(int color, float width, float r) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(r)); g.setColor(0); g.setStroke(px(width), color);
        return g;
    }

    // ------------------------------------------------------------------ data

    /** Recently watched channels first, then the rest of the list (ten at most). */
    private List<LocalTv.Entry> channels() {
        List<LocalTv.Entry> all = Live.cached, out = new ArrayList<>();
        hasRecent = false;
        if (all == null) return out;
        String rc = recent();
        if (!rc.isEmpty()) for (String u : rc.split("\n")) for (LocalTv.Entry e : all) if (e.getChannel().getUrl().equals(u) && !out.contains(e)) { out.add(e); break; }
        hasRecent = !out.isEmpty();
        for (LocalTv.Entry e : all) { if (out.size() >= 10) break; if (!out.contains(e)) out.add(e); }
        return out;
    }

    private String recent() { return h.getSharedPreferences("live", Context.MODE_PRIVATE).getString("recent", ""); }

    /** "All" (null), then the first four categories of the list. */
    private List<LocalTv.Category> categories() {
        List<LocalTv.Category> out = new ArrayList<>(); out.add(null);
        List<LocalTv.Entry> all = Live.cached;
        if (all != null) for (LocalTv.Entry e : all) { if (out.size() >= 5) break; LocalTv.Category c = e.getCategory(); if (c != null && !out.contains(c)) out.add(c); }
        return out;
    }

    private Epg.Programme onAir(LocalTv.Entry e) {
        if (Live.epg == null) return null;
        Instant now = Instant.now();
        List<Epg.Programme> s = Live.epg.schedule(e.getName(), now, e.getChannel().getTvgId());
        return s != null && !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
    }

    private String title(LocalTv.Entry e) { Epg.Programme p = onAir(e); return p != null && !p.getTitle().isEmpty() ? p.getTitle() : e.getName(); }

    private String category(LocalTv.Entry e) { return OnboardingText.INSTANCE.category(lang, e.getCategory()); }

    private float progress(LocalTv.Entry e) {
        Epg.Programme p = onAir(e);
        if (p == null) return 0.5f;
        long total = Math.max(1, p.getStop().getEpochSecond() - p.getStart().getEpochSecond());
        return Math.min(1f, Math.max(0f, (Instant.now().getEpochSecond() - p.getStart().getEpochSecond()) / (float) total));
    }

    /** "12 min left  ·  " while a programme is known, else the category. */
    private String left(LocalTv.Entry e) {
        Epg.Programme p = onAir(e);
        if (p == null) return category(e) + "  ·  ";
        return I18n.get(lang, "tv.mh_left_min", Math.max(1, (p.getStop().getEpochSecond() - Instant.now().getEpochSecond()) / 60)) + "  ·  ";
    }

    /** " · 14.30": when the next programme starts, if known. */
    private String nextTime(LocalTv.Entry e) {
        Epg.Programme p = onAir(e);
        if (p == null) return "";
        SimpleDateFormat f = new SimpleDateFormat("HH.mm", Locale.ROOT); f.setTimeZone(Prayer.tz(h));
        return " · " + f.format(new Date(p.getStop().toEpochMilli()));
    }

    private String hiLo() {
        JSONObject d = h.weatherDaily();
        JSONArray hi = d == null ? null : d.optJSONArray("temperature_2m_max"), lo = d == null ? null : d.optJSONArray("temperature_2m_min");
        if (hi == null || lo == null || hi.length() == 0 || lo.length() == 0) return "";
        return "  ·  H " + Math.round(hi.optDouble(0)) + "°  L " + Math.round(lo.optDouble(0)) + "°";
    }

    /** {"Asr", "15.14"} from Home's next-prayer line. */
    private String[] prayer() {
        String l = h.nextPrayerLine().trim();
        int i = l.lastIndexOf(' ');
        return i < 0 ? new String[]{l, ""} : new String[]{l.substring(0, i).trim(), l.substring(i + 1)};
    }

    private String fmt(String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.forLanguageTag(lang)); f.setTimeZone(Prayer.tz(h));
        return f.format(new Date());
    }

    private void open(LocalTv.Entry e) {
        h.hero.stopPreview();
        h.start(new Intent(h, LiveTv.class).putExtra("url", e.getChannel().getUrl()));
    }

    // ------------------------------------------------------------------ views

    interface Focus { void on(boolean f); }

    /** Focusable with a ring (radius < 0: the view draws its own) and a small lift; remembers itself for focusLast(). */
    private void focusable(View v, float r, Runnable click, Focus extra, boolean lift) {
        v.setFocusable(true); v.setClickable(true);
        v.setOnClickListener(x -> click.run());
        v.setOnFocusChangeListener((x, f) -> {
            if (f) last = x;
            if (r >= 0) x.setForeground(f ? ringDrawable(r) : null);
            if (lift) x.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(Ui.dur(h, Ui.FAST)).start();
            if (f && x.getParent() instanceof FrameLayout && !(x.getParent() instanceof LinearLayout)) x.bringToFront(); // lifted over its neighbours
            if (extra != null) extra.on(f);
        });
    }

    private static View.OnFocusChangeListener chain(View.OnFocusChangeListener a, View.OnFocusChangeListener b) {
        return (v, f) -> { if (a != null) a.onFocusChange(v, f); b.onFocusChange(v, f); };
    }

    private Drawable ringDrawable(float r) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(r)); g.setColor(0); g.setStroke(px(5), ring);
        return g;
    }

    private TextView button(String label, int icon, int fill, int text, String tag, Runnable click) {
        TextView b = tv(label, 26, 700, text);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(34), 0, px(40), 0);
        Drawable d = h.getDrawable(icon).mutate(); d.setTint(text); d.setBounds(0, 0, px(28), px(28));
        b.setCompoundDrawablesRelative(d, null, null, null); b.setCompoundDrawablePadding(px(14));
        b.setBackground(round(fill, 999));
        b.setTag(tag);
        focusable(b, 999, click, null, true);
        return b;
    }

    private void menu(LinearLayout bar, String label, String tag, Runnable click) {
        TextView t = tv(label, 24, 500, 0xFFFFFFFF); t.setPadding(px(16), px(8), px(16), px(8));
        t.setTag(tag);
        focusable(t, -1, click, f -> t.setBackground(f ? round(0xFF0A84FF, 8) : null), false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginStart(px(12));
        bar.addView(t, lp);
    }

    private void tab(LinearLayout tabs, String label, boolean on, String tag, Runnable click) {
        TextView t = tv(label, 24, on ? 700 : 500, on ? Ui.ON_PRIMARY : 0xE6FFFFFF);
        t.setPadding(px(28), 0, px(28), 0); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackground(on ? round(Ui.PRIMARY, 999) : null);
        t.setTag(tag);
        focusable(t, 999, click == null ? () -> { } : click, f -> { if (f) scrollBody(0); }, false);
        tabs.addView(t, new LinearLayout.LayoutParams(-2, px(64)));
    }

    private void roundIcon(LinearLayout parent, int icon, String tag, int size, int fill, int tint, Runnable click) {
        FrameLayout b = new FrameLayout(h);
        if (fill != 0) b.setBackground(oval(fill));
        b.addView(Ui.icon(h, icon, 0, tint), new LayoutParams(px(size * 0.42f), px(size * 0.42f), Gravity.CENTER));
        b.setTag(tag);
        String name = icon == R.drawable.ic_search_cari ? "tv.cari_title" : icon == R.drawable.ic_toggles ? "tv.control_center" : icon == R.drawable.ic_user ? "tv.cc_switch_profile" : "tv.v2_settings";
        b.setContentDescription(I18n.get(lang, name)); // icon-only: TalkBack reads this
        focusable(b, size / 2f, click, null, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(size), px(size)); lp.setMarginStart(px(14));
        parent.addView(b, lp);
    }

    private TextView iconLine(FrameLayout parent, int icon, int tint, float size, float y) {
        ImageView i = Ui.icon(h, icon, 0, tint); parent.addView(i, at(28, y, 34, 34));
        TextView t = tv("", size, 600, ink); parent.addView(t, at(78, y - 2, 460, -1));
        return t;
    }

    /** A channel picture: its last captured frame, else its logo on a tinted card. */
    private FrameLayout shot(LocalTv.Entry e, float w, float hgt, float r) {
        FrameLayout f = new FrameLayout(h);
        int bg = Tile.blend(0xFF1B2440, 0xFF000000 | (e.getName().hashCode() & 0x00FFFFFF), 0.35f);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{bg, Tile.blend(bg, 0xFF000000, 0.6f)});
        gd.setCornerRadius(px(r));
        f.setBackground(gd);
        Ui.clip(f, px(r));
        ImageView logo = new ImageView(h); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView fb = tv("", Math.min(hgt * 0.28f, 90), 700, 0x66FFFFFF); fb.setGravity(Gravity.CENTER);
        f.addView(fb, new LayoutParams(-1, -1));
        float lw = Math.min(w * 0.42f, 300), lh = Math.min(hgt * 0.42f, 180);
        f.addView(logo, new LayoutParams(px(lw), px(lh), Gravity.CENTER));
        Ui.bindLogo(e.getChannel().getLogo(), logo, fb, e.getName());
        ImageView snap = new ImageView(h); snap.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(snap, new LayoutParams(-1, -1));
        String url = e.getChannel().getUrl(); int width = px(w);
        Net.local.execute(() -> { // decoded off the UI thread: a rebuild places many cards at once
            Bitmap b = snapshot(url, width);
            if (b != null) snap.post(() -> snap.setImageBitmap(b));
        });
        return f;
    }

    private Bitmap snapshot(String url, int width) {
        java.io.File file = LivePreview.snapshot(h, url);
        if (file == null) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            int sample = 1; while (o.outWidth / (sample * 2) >= width) sample *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = sample; o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getPath(), o);
        } catch (OutOfMemoryError | RuntimeException ex) { return null; }
    }

    private ImageView appImage(Home.App a, float size, float r) {
        ImageView iv = new ImageView(h);
        if (a == null) {
            iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setPadding(px(size * 0.22f), px(size * 0.22f), px(size * 0.22f), px(size * 0.22f));
            iv.setBackground(round(0xFF8E8E93, r));
            return iv;
        }
        iv.setImageDrawable(a.banner);
        iv.setScaleType(a.icon ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        if (!a.icon && r > 0) Ui.clip(iv, px(r));
        return iv;
    }

    private View liveBadge() {
        TextView b = tv(I18n.get(lang, "tv.mh_live"), 20, 700, 0xFFFFFFFF); b.setLetterSpacing(0.08f);
        b.setPadding(px(14), px(6), px(14), px(6)); b.setBackground(round(Ui.LIVE_BADGE, 8));
        return b;
    }

    private FrameLayout panel(int fill, int stroke, float r) {
        FrameLayout f = new FrameLayout(h); f.setBackground(box(fill, stroke, stroke == 0 ? 0 : 1, r)); f.setClipChildren(false);
        return f;
    }

    private View shade(int top, int bottom) {
        int mid = ((int) ((bottom >>> 24) * 0.55f) << 24) | (bottom & 0xFFFFFF); // the lower half already darkens: titles and kickers stay legible
        View v = new View(h); v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, top, mid, bottom})); return v;
    }

    private View shadeLR(int left, int right) {
        View v = new View(h); v.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{left, left & 0xB3FFFFFF, right})); return v;
    }

    private GradientDrawable round(int fill, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(px(r)); return g; }

    private GradientDrawable box(int fill, int stroke, float strokePx, float r) {
        GradientDrawable g = round(fill, r);
        if (strokePx > 0) g.setStroke(Math.max(1, px(strokePx)), stroke);
        return g;
    }

    private static GradientDrawable oval(int fill) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(fill); return g; }

    private int px(float v) { return Math.round(v * S); }

    private LayoutParams at(float x, float y, float w, float hgt) {
        LayoutParams p = new LayoutParams(w < 0 ? -2 : px(w), hgt < 0 ? -2 : px(hgt));
        p.leftMargin = px(x); p.topMargin = px(y);
        return p;
    }

    private TextView tv(String s, float sizePx, int wght, int color) {
        TextView t = new TextView(h);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * S * Ui.textScale(h));
        t.setTypeface(Ui.font(h, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
        return t;
    }

    /** A Material 3 Expressive shape (circle, cookie, squircle, sunny) with the picture inside it and its own focus ring. */
    static final class Shaped extends ImageView {
        private final int kind, fill, ringColor;
        private final float ringW;
        private final Path path = new Path();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean focused;

        Shaped(Context c, int kind, int fill, float ringW, int ringColor) {
            super(c); this.kind = kind; this.fill = fill; this.ringW = ringW; this.ringColor = ringColor;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ringW); p.setColor(ringColor);
        }

        void setRing(boolean on) { focused = on; invalidate(); }

        @Override protected void onSizeChanged(int w, int hh, int ow, int oh) {
            super.onSizeChanged(w, hh, ow, oh);
            path.reset();
            float in = ringW, cx = w / 2f, cy = hh / 2f, r = Math.min(w, hh) / 2f - in;
            if (kind == 0) path.addCircle(cx, cy, r, Path.Direction.CW);
            else if (kind == 2) path.addRoundRect(in, in, w - in, hh - in, r * 0.62f, r * 0.62f, Path.Direction.CW);
            else {
                int n = kind == 1 ? 9 : 12; float amp = kind == 1 ? 0.075f : 0.05f;
                for (int i = 0; i <= 360; i += 2) {
                    double t = Math.toRadians(i);
                    float rr = r * (1 - amp + amp * (float) Math.cos(n * t));
                    float x = cx + rr * (float) Math.cos(t), y = cy + rr * (float) Math.sin(t);
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
            }
        }

        @Override protected void onDraw(Canvas c) {
            c.save(); c.clipPath(path); c.drawColor(fill); super.onDraw(c); c.restore();
            if (focused) c.drawPath(path, p);
        }
    }
}
