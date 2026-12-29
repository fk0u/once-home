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
        if (!Home.contentFirst(c)) return "mac".equals(s) || "compact".equals(s) || "material".equals(s) || "classic".equals(s); // v1: the calm Home of the drafts (tvOS and Clean keep Home's own; Classic has one Home)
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
        ring = "mac".equals(look) ? 0xFF0A84FF : "material".equals(look) ? Flow.LILAC : light ? 0xFF2F6BFF : 0xFFFFFFFF;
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
        StringBuilder b = new StringBuilder(lang).append(h.kids() ? "/kids" : h.guest() ? "/guest" : ""); // a child's has no search or settings
        List<LocalTv.Entry> ch = Live.cached;
        if (ch != null) for (int i = 0; i < Math.min(10, ch.size()); i++) { LocalTv.Entry e = ch.get(i); b.append('|').append(e.getName()).append('@').append(e.getChannel().getUrl()).append('/').append(e.getCategory()); } // a refreshed source or category replaces the card
        b.append('#').append(recent());
        b.append('#'); for (Home.App a : h.dock) b.append(a.pkg).append(',');
        if ("classic".equals(look)) b.append('#').append(HomeDock.dockPackages(h)); // its row holds every app: pinning one may leave the order as it was
        b.append('#'); for (Trending.Video v : h.posters()) b.append(v.id).append(',');
        JSONObject m = h.phoneMedia();
        b.append('#').append(m == null ? "" : m.optString("title") + "/" + m.optString("artist")); // a new song redraws the music widget
        b.append('#').append(Hero.wallPick(h)).append(Hero.hasMine(h)).append(String.valueOf(Hero.chosen(h)).hashCode()).append(Avatar.file(h).lastModified()).append(Cfg.p(h).getString("app_art", "theme")); // a new background or icon style redraws the layout
        b.append('#').append(Bola.sign(h, Bola.lead(h, 4)));
        for (tv.clean.home.theme.Part p : tv.clean.home.theme.Part.values()) b.append(h.part(p) ? '1' : '0'); // switched in Settings or by the viewer's theme
        b.append('#').append(System.currentTimeMillis() / 300_000);
        return b.toString();
    }

    private void build() {
        View f = findFocus();
        Object key = f == null ? null : f.getTag();
        boolean hadContent = primary != null && !chans.isEmpty(); // the first build may come before the channels: then focus the main button once they are in
        removeAllViews(); ticks.clear(); primary = null; last = null; body = null;
        chans = channels();
        if ("material".equals(look)) material(); // Material Flow has one Home
        else if ("classic".equals(look)) klasik(); // Classic too: the 2013 Apple TV main menu
        else if (!Home.contentFirst(h)) switch (look) { // v1: the look's calm Home
            case "mac": macV1(); break;
            default: ringkasV1(); break;
        } else switch (look) { // v2: content first
            case "mac": mac(); break;
            case "compact": ringkas(); break;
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

    // ------------------------------------------------------------------ Material Flow: one Home (the v2 layout with the v1 hero)

    private int heroAt, heroFill; // which channel is up; which filling of the hero this is (a late logo must not colour the next one)
    private final Runnable heroTurn = () -> { if (!isShown()) { postDelayed(this.heroTurn, 12_000); return; } heroAt++; flowHero(true); }; // covered: wait, don't rebuild

    private FrameLayout matHero;
    private static final float ML = 96, MR = 1824, CW = MR - ML; // the page's margins on the 1920 grid: every row lines up on them

    /** Top bar: the ONCE mark and the tab pill on the left; search, Control Center, profile, then the clock with
     *  the date and the weather under it (Pixel's "At a glance") on the right. */
    private void flowTop(FrameLayout into) {
        LinearLayout mark = new LinearLayout(h); mark.setGravity(Gravity.CENTER_VERTICAL);
        mark.addView(Ui.icon(h, R.drawable.ic_tv, 0, Flow.LILAC), new LinearLayout.LayoutParams(px(44), px(44)));
        TextView w = tv("ONCE", 34, 800, Flow.TEXT); w.setPadding(px(12), 0, px(24), 0); mark.addView(w);
        View bar = new View(h); bar.setBackgroundColor(0x40FFFFFF); mark.addView(bar, new LinearLayout.LayoutParams(px(2), px(40)));
        into.addView(mark, at(ML, 54, -1, 52));
        LinearLayout tabs = new LinearLayout(h); tabs.setGravity(Gravity.CENTER_VERTICAL); tabs.setPadding(px(7), px(7), px(7), px(7));
        tabs.setBackground(round(0x2EFFFFFF, 999));
        tab(tabs, I18n.get(lang, "tv.v2_for_you"), true, "t:home", null);
        tab(tabs, I18n.get(lang, "tv.mh_tab_media"), false, "t:live", () -> h.start(new Intent(h, LiveTv.class)));
        tab(tabs, I18n.get(lang, "tv.mh_tab_apps"), false, "t:apps", h::openPad);
        tab(tabs, I18n.get(lang, "tv.v2_library"), false, "t:lib", () -> h.openSheet(new Film(h)));
        into.addView(tabs, at(ML + 232, 38, -1, 86));
        LinearLayout right = new LinearLayout(h); right.setGravity(Gravity.CENTER_VERTICAL);
        if (!h.kids()) roundIcon(right, R.drawable.ic_search_cari, "t:find", 72, 0x2EFFFFFF, Flow.TEXT, () -> h.openSheet(new Cari(h)));
        roundIcon(right, R.drawable.ic_toggles, "t:cc", 72, 0x2EFFFFFF, Flow.TEXT, h::openControl);
        roundIcon(right, R.drawable.ic_user, "t:me", 72, Flow.PEACH, Flow.ON_PEACH, h::showProfiles);
        LinearLayout time = new LinearLayout(h); time.setOrientation(LinearLayout.VERTICAL); time.setGravity(Gravity.END); time.setPadding(px(26), 0, 0, 0);
        TextView clock = tv("", 44, 700, Flow.TEXT); clock.setGravity(Gravity.END); clock.setEllipsize(null);
        clock.setMinWidth(Math.round(clock.getPaint().measureText("00:00")) + px(4)); // never narrower than the time, whatever the line under it
        time.addView(clock);
        TextView glance = tv("", 21, 500, Flow.TEXT2); glance.setGravity(Gravity.END); time.addView(glance);
        if (h.part(tv.clean.home.theme.Part.CLOCK)) right.addView(time);
        ticks.add(() -> {
            clock.setText(h.clock.getText().toString().replace('.', ':'));
            String wx = weatherLine();
            glance.setText(fmt("EEE, d MMM") + (wx.isEmpty() ? "" : "  ·  " + wx));
        });
        LayoutParams rl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); rl.topMargin = px(40); rl.rightMargin = px(1920 - MR);
        into.addView(right, rl);
    }

    /** Material Flow's Home (always this one: Content first does not apply): the hero, the apps' real banners, then
     *  what's on now and more channels. Rows hide when they have nothing to show; everything fits the page margins. */
    private void material() {
        body = new FrameLayout(h); body.setClipChildren(false);
        addView(body, new LayoutParams(-1, px(1830))); // taller than the screen: the lower rows slide up into view
        flowTop(body);
        boolean lead = h.part(tv.clean.home.theme.Part.HERO), more = h.part(tv.clean.home.theme.Part.CHANNELS); // switched in Settings, or by the viewer's own theme
        matHero = lead ? new FrameLayout(h) : null; heroAt = 0;
        if (lead) { matHero.setClipChildren(false); body.addView(matHero, at(ML, 146, CW, 392)); }
        flowHero(false);

        List<Home.App> apps = h.dock;
        int n = Math.min(7, apps.size());
        float y = lead ? 566 : 176;
        body.addView(tv(I18n.get(lang, "tv.flow_fav_apps"), 32, 700, Flow.TEXT), at(ML, y, -1, -1));
        TextView hold = tv(I18n.get(lang, "tv.home_hold_ok_opts"), 24, 500, Flow.TEXT2); hold.setGravity(Gravity.END); hold.setAlpha(0f);
        LayoutParams hp = at(0, y + 6, -1, -1); hp.gravity = Gravity.TOP | Gravity.END; hp.rightMargin = px(1920 - MR); body.addView(hold, hp);
        float gap = 18, grid = 112, pw = Math.min(246, n == 0 ? 246 : (CW - grid - n * gap) / n), ph = pw * 9 / 16f; // whole TV banners, never cropped
        for (int i = 0; i <= n; i++) {
            final Home.App a = i == n ? null : apps.get(i);
            FrameLayout pill = new FrameLayout(h);
            if (a == null) {
                pill.setBackground(round(0x33FFFFFF, Flow.R_CARD));
                pill.addView(Ui.icon(h, R.drawable.ic_layout_grid, 0, Flow.LILAC), new LayoutParams(px(50), px(50), Gravity.CENTER));
            } else {
                Drawable art = a.card != null ? a.card : a.banner;
                pill.setBackgroundColor(art == null ? Flow.SURFACE : Ui.average(art) | 0xFF000000);
                ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setImageDrawable(art);
                pill.addView(iv, new LayoutParams(-1, -1));
                if (a.module != null) { TextView get = Ui.installBadge(h, lang, px(20)); pill.addView(get, new LayoutParams(-2, -2, Gravity.TOP | Gravity.END)); }
                Ui.clip(pill, px(Flow.R_CARD));
            }
            pill.setTag(a == null ? "t:all" : "t:" + a.pkg); pill.setContentDescription(appLabel(a));
            focusable(pill, Flow.R_CARD, () -> launch(a), f -> { if (f) scrollBody(0); hold.animate().alpha(f && a != null ? 1f : 0f).setDuration(Ui.dur(h, Ui.FAST)).start(); }, true);
            if (a != null) pill.setOnLongClickListener(v -> { h.openSheet(new Sheets.AppMenu(h, a, null)); return true; }); // take off, move, app info
            body.addView(pill, at(ML + i * (pw + gap), y + 50, a == null ? grid : pw, ph));
        }
        y += 50 + ph + 34;

        if (!more) return;
        float cw = (CW - 3 * 24) / 4f, ch = 236;
        int down = 0; // how far the rows under the matches moved down
        List<tech.kousozo.tahoetv.core.Football.Match> games = Bola.lead(h, 4);
        if (!games.isEmpty()) { // football first: the coming matches and where they air
            body.addView(tv(I18n.get(lang, "ball.row"), 32, 700, Flow.TEXT), at(ML, y, -1, -1));
            for (int i = 0; i < games.size(); i++) {
                tech.kousozo.tahoetv.core.Football.Match m = games.get(i);
                FrameLayout c = Bola.card(h, m, S, cw, ch, Flow.R_CARD);
                c.setTag("t:m" + i);
                focusable(c, Flow.R_CARD, () -> { Bola.press(h, m); refresh(); }, f -> { if (f) scrollBody(lead ? -170 : 0); }, true);
                c.setOnLongClickListener(v -> { h.openSheet(new Bola(h, false)); return true; }); // hold OK: every match
                body.addView(c, at(ML + i * (cw + 24), y + 50, cw, ch));
            }
            down = Math.round(50 + ch + 40); y += down;
        }
        final int below = down;
        if (chans.isEmpty()) return; // no channels yet: the hero already says how to get them
        body.addView(tv(I18n.get(lang, hasRecent ? "tv.flow_continue_row" : "tv.v2_on_now"), 32, 700, Flow.TEXT), at(ML, y, -1, -1));
        for (int i = 0; i < Math.min(4, chans.size()); i++) {
            LocalTv.Entry e = chans.get(i);
            FrameLayout c = flowCard(e, i, cw, ch);
            c.setTag("t:ch" + i);
            focusable(c, Flow.R_CARD, () -> open(e), f -> { if (f) scrollBody((lead ? -170 : 0) - below); }, true);
            c.setOnLongClickListener(v -> { h.openSheet(FlowDetail.channel(h, e)); return true; }); // hold OK: the detail page
            body.addView(c, at(ML + i * (cw + 24), y + 50, cw, ch));
        }
        y += 50 + ch + 40;
        if (chans.size() > 4) {
            body.addView(tv(I18n.get(lang, "tv.flow_more_channels"), 32, 700, Flow.TEXT), at(ML, y, -1, -1));
            for (int i = 4; i < Math.min(8, chans.size()); i++) {
                LocalTv.Entry e = chans.get(i);
                FrameLayout c = flowCard(e, i, cw, ch);
                c.setTag("t:ch" + i);
                focusable(c, Flow.R_CARD, () -> open(e), f -> { if (f) scrollBody((lead ? -470 : -80) - below); }, true);
                c.setOnLongClickListener(v -> { h.openSheet(FlowDetail.channel(h, e)); return true; });
                body.addView(c, at(ML + (i - 4) * (cw + 24), y + 50, cw, ch));
            }
        }
    }

    /** The hero banner (from the v1 draft): "LIVE · category", the programme (or the channel), who airs it and how long
     *  is left with a progress line, Watch (or Continue for the channel watched last) and Details, the picture in a blob
     *  on the pink wash, and dots. It turns to the next channel every 12 s with a soft fade. */
    private void flowHero(boolean fade) {
        if (matHero == null) return;
        removeCallbacks(heroTurn);
        if (fade && Ui.motion(h) > 0) {
            matHero.animate().alpha(0f).setDuration(Ui.dur(h, Ui.FAST)).withEndAction(() -> { fillHero(); matHero.animate().alpha(1f).setDuration(Ui.dur(h, Ui.MED)).start(); }).start();
        } else fillHero();
    }

    private void fillHero() {
        int n = Math.min(4, chans.size());
        boolean had = matHero.findFocus() != null;
        matHero.removeAllViews();
        float x = 64;
        if (n == 0) { // nothing to watch yet: say so, and where to fix it
            matHero.setBackground(Flow.hero(Flow.VIOLET, px(Flow.R_HERO)));
            matHero.addView(tv(I18n.get(lang, "tv.flow_empty_title"), 72, 800, 0xFFFFFFFF), at(x - 4, 96, 1000, -1));
            matHero.addView(tv(I18n.get(lang, "tv.flow_empty_sub"), 30, 500, Flow.TEXT2), at(x, 196, 1000, -1));
            TextView go = button(I18n.get(lang, "tv.flow_open_live"), R.drawable.ic_tv, Flow.LILAC, Flow.ON_LILAC, "t:go", () -> h.start(new Intent(h, LiveTv.class)));
            matHero.addView(go, at(x - 10, 272, -1, 90));
            primary = go;
            return;
        }
        int idx = heroAt % n;
        LocalTv.Entry e = chans.get(idx);
        final int at = ++heroFill;
        Identity.tint(e, c -> { if (at == heroFill && matHero != null) matHero.setBackground(Flow.hero(Skin.on(h) != null ? Flow.VIOLET : c, px(Flow.R_HERO))); }); // the banner wears the channel's own colour
        Flow.ShapeFrame pic = new Flow.ShapeFrame(h, 1);
        Identity.tint(e, c -> pic.setBackgroundColor(Tile.blend(Identity.tone(Skin.on(h) != null ? Flow.LILAC : c, 0.95f), 0xFFFFFFFF, 0.72f)));
        FrameLayout sh = new FrameLayout(h); picture(sh, e, 190, 130, 356, 0x99000000); pic.addView(sh, new LayoutParams(-1, -1));
        matHero.addView(pic, at(1236, 18, 356, 356));
        LinearLayout chip = new LinearLayout(h); chip.setGravity(Gravity.CENTER_VERTICAL); chip.setPadding(px(18), px(8), px(22), px(8));
        chip.setBackground(round(Flow.LIVE, 999));
        View dot = new View(h); dot.setBackground(oval(0xFFFFFFFF)); chip.addView(dot, new LinearLayout.LayoutParams(px(14), px(14)));
        TextView ct = tv(I18n.get(lang, "tv.mh_live") + "  ·  " + category(e), 24, 700, 0xFFFFFFFF); ct.setPadding(px(10), 0, 0, 0); chip.addView(ct);
        matHero.addView(chip, at(x, 40, -1, -1));
        Epg.Programme p = onAir(e);
        boolean known = p != null && !p.getTitle().isEmpty();
        matHero.addView(tv(known ? p.getTitle() : e.getName(), 84, 800, 0xFFFFFFFF), at(x - 4, 94, 1080, -1));
        String meta = known ? e.getName() + "  ·  " + left(e).replace("  ·  ", "") + nextTime(e).replace(" · ", "  ·  " + I18n.get(lang, "tv.v2_next") + " ")
                : I18n.get(lang, "tv.flow_live_now", e.getName());
        matHero.addView(tv(meta, 28, 500, 0xE6FFFFFF), at(x, 198, 1080, -1));
        if (known) { // how far the programme is
            View track = new View(h); track.setBackground(round(0x40FFFFFF, 999)); matHero.addView(track, at(x, 246, 420, 6));
            View fill = new View(h); fill.setBackground(round(Flow.LILAC, 999)); matHero.addView(fill, at(x, 246, Math.max(12, 420 * progress(e)), 6));
        }
        boolean resume = hasRecent && idx == 0; // the channel watched last: carry on with it
        TextView go = button(I18n.get(lang, resume ? "tv.v2_continue" : "home.watch"), R.drawable.ic_play, Flow.LILAC, Flow.ON_LILAC, "t:go", () -> open(e));
        go.setOnFocusChangeListener(chain(go.getOnFocusChangeListener(), (v, f) -> { if (f) scrollBody(0); }));
        primary = go;
        TextView d = button(I18n.get(lang, "tv.mh_details"), R.drawable.ic_info, 0x33FFFFFF, 0xFFFFFFFF, "t:info", () -> h.openSheet(FlowDetail.channel(h, e))); // Material Flow's detail page
        d.setOnFocusChangeListener(chain(d.getOnFocusChangeListener(), (v, f) -> { if (f) scrollBody(0); }));
        LinearLayout acts = new LinearLayout(h); acts.setGravity(Gravity.CENTER_VERTICAL); acts.setClipChildren(false); // the two buttons side by side, one gap apart
        acts.addView(go, new LinearLayout.LayoutParams(-2, px(88)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, px(80)); dl.setMarginStart(px(20)); acts.addView(d, dl);
        matHero.addView(acts, at(x, 272, -1, 88));
        LinearLayout dots = new LinearLayout(h); dots.setOrientation(LinearLayout.VERTICAL); // down the right edge, clear of the picture
        for (int i = 0; i < n && n > 1; i++) {
            View dd = new View(h); boolean on = i == idx;
            dd.setBackground(round(on ? 0xFFFFFFFF : 0x80FFFFFF, 999));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(12), px(on ? 44 : 12)); if (i > 0) lp.topMargin = px(10); dots.addView(dd, lp);
        }
        LayoutParams dp = new LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL); dp.rightMargin = px(40); matHero.addView(dots, dp);
        if (had) go.requestFocus();
        if (n > 1 && Ui.motion(h) > 0) postDelayed(heroTurn, 12_000);
    }

    /** An "on now" card: the channel's picture (or its logo on soft waves), its name in a dark pill and, when the
     *  guide knows it, the programme with how far along it is. */
    private FrameLayout flowCard(LocalTv.Entry e, int i, float w, float hgt) {
        FrameLayout c = new FrameLayout(h);
        Identity.tint(e, col -> c.setBackground(Flow.card(col, i, px(Flow.R_CARD))));
        Ui.clip(c, px(Flow.R_CARD));
        picture(c, e, w * 0.40f, hgt * 0.40f, w, 0x8CFFFFFF);
        TextView nm = tv(e.getName(), 24, 700, 0xFFFFFFFF); nm.setPadding(px(16), px(6), px(16), px(6)); nm.setBackground(round(0xB31E1424, 999));
        c.addView(nm, at(20, 18, -1, -1));
        Epg.Programme p = onAir(e);
        if (p != null && !p.getTitle().isEmpty()) {
            c.addView(shade(0x00000000, 0xD9140C18), at(0, hgt * 0.45f, w, hgt * 0.55f));
            c.addView(tv(p.getTitle(), 24, 700, 0xFFFFFFFF), at(20, hgt - 62, w - 40, -1));
            View track = new View(h); track.setBackgroundColor(0x40FFFFFF); c.addView(track, at(0, hgt - 6, w, 6));
            View fill = new View(h); fill.setBackgroundColor(Flow.LILAC); c.addView(fill, at(0, hgt - 6, w * progress(e), 6));
        }
        return c;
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
        SimpleDateFormat hm = new SimpleDateFormat(Acct.hm(h), Locale.ROOT); hm.setTimeZone(Prayer.tz(h));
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

    // ------------------------------------------------------------------ Classic 2013: the Apple TV 3 main menu, in ONCE's names

    /** Classic: everything scrolls together (the Top Shelf leaves the screen when focus goes below the first row). */
    private FrameLayout kPage, kShelf;
    private String kShelfKey;
    private static final float K_SHELF = 470, K_GRID = 512, K_ROW = 236, K_TW = 300, K_TH = 170, K_GAP = 56;
    private static final int K_BLUE = 0xFF4AA3FF;

    /** One Home, like the 2013 Apple TV: a bright Top Shelf whose posters follow the focused tile, a black floor with
     *  five glossy tiles per row and their names under them, a blue glowing outline for focus, no clock, no chrome. */
    private void klasik() {
        View black = new View(h); black.setBackgroundColor(0xFF000000); addView(black, new LayoutParams(-1, -1));
        kPage = new FrameLayout(h); kPage.setClipChildren(false); kPage.setClipToPadding(false);
        addView(kPage, new LayoutParams(-1, -1));
        kShelf = new FrameLayout(h); // clips: the reflections end on the shelf's edge
        kShelf.setBackground(new KShelfBg());
        kPage.addView(kShelf, at(0, 0, 1920, K_SHELF));
        kShelfKey = null;
        kFillShelf("live");

        // The tiles: ONCE's own channels first (as Movies, TV Shows, Music, Computers, Settings were), then every app
        List<Object> items = new ArrayList<>();
        Home.App live = null, music = null, games = null;
        List<String> pins = HomeDock.dockPackages(h);
        List<Home.App> off = new ArrayList<>(); // Music or Karkade taken off: they leave the first row for the very end, where they can be pinned again
        for (Home.App a : h.dock) {
            if (LiveTv.PKG.equals(a.pkg)) live = a;
            else if ((kGames(a) || kMusic(a)) && !pins.contains(a.pkg)) off.add(a);
            else if (kGames(a)) { if (games == null) games = a; }
            else if (kMusic(a) && music == null) music = a;
        }
        boolean loading = h.dock.isEmpty() && !h.kids(); // never for a child: only their allowed apps, once loaded. The apps come a few seconds after a cold start: the first row is up at once, the rest follows
        if (loading) {
            live = new Home.App(); live.pkg = LiveTv.PKG; live.label = "ONCE Live";
            live.launch = new Intent(h, LiveTv.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        if (live != null) items.add(live);
        items.add("film");
        if (music != null) items.add(music); else if (loading) items.add("music");
        if (games != null) items.add(games); else if (loading) items.add("games");
        if (!h.kids()) items.add("settings");
        for (Home.App a : h.dock) if (a != live && a != music && a != games && !off.contains(a)) items.add(a);
        items.addAll(off);

        int rows = (items.size() + 4) / 5; // the page is as tall as its rows, or the names under the lower rows get no room
        kPage.getLayoutParams().height = Math.max(h.H, px(K_GRID + rows * K_ROW + 120)); kPage.requestLayout();
        for (int i = 0; i < items.size(); i++) {
            int r = i / 5, c = i % 5;
            float x = (1920 - 5 * K_TW - 4 * K_GAP) / 2f + c * (K_TW + K_GAP), y = K_GRID + r * K_ROW;
            Object it = items.get(i);
            kTile(it, x, y, r);
        }
    }

    /** A glossy tile with the name under it; the focused one wears the 2013 blue glow. */
    private void kTile(Object it, float x, float y, int row) {
        Home.App a = it instanceof Home.App ? (Home.App) it : null;
        String label; int base, glyph = 0; Drawable art = null, iconArt = null; boolean real = false; String shelf = "live"; Runnable click;
        if (a == null && "film".equals(it)) {
            label = I18n.get(lang, "tv.v2_library"); base = 0xFF8B5CF6; glyph = R.drawable.ic_film; shelf = "film";
            click = () -> h.openSheet(new Film(h));
        } else if ("music".equals(it) || "games".equals(it)) { // still loading: the tile as it will be, OK waits for the app
            boolean g = "games".equals(it);
            label = g ? AppInstaller.KARKADE.label : AppInstaller.ONMUSIC.label;
            base = g ? 0xFF34C759 : 0xFFFF8A1E; glyph = g ? R.drawable.ic_gamepad_2 : R.drawable.ic_music; if (!g) shelf = "film";
            click = () -> {};
        } else if (a == null) {
            label = I18n.get(lang, "tv.v2_settings"); base = 0xFF8E9399; glyph = R.drawable.ic_settings;
            click = () -> h.openSheet(new Pengaturan(h));
        } else {
            label = a.label;
            ThemeArt.Brand b = ThemeArt.brand(a);
            if (Pack.style(h, a.pkg) != null && a.real != null) { base = Ui.average(a.real) | 0xFF000000; art = a.real; } // it wears the pack
            else if (LiveTv.PKG.equals(a.pkg)) { base = 0xFF1E8BF0; glyph = R.drawable.ic_tv; }
            else if (kGames(a)) { base = 0xFF34C759; glyph = R.drawable.ic_gamepad_2; }
            else if (kMusic(a)) { base = 0xFFFF8A1E; glyph = R.drawable.ic_music; shelf = "film"; }
            else if (a.real != null) { base = Ui.average(a.real) | 0xFF000000; art = a.real; real = true; } // the app's own TV banner, under the 2013 glass
            else if (b != null) { base = b.color; art = ThemeArt.atv(h, b, a.label); } // no banner of its own: a 2013-style channel tile drawn for ONCE
            else { Drawable ic = HomeDock.rawIcon(h, h.getPackageManager(), a); base = ic != null ? Tile.blend(Ui.average(ic) | 0xFF000000, 0xFF000000, 0.15f) : 0xFF3A3D42; iconArt = ic; }
            final Home.App app = a;
            click = () -> h.launch(app.launch, app, null);
        }
        final String shelfKey = shelf;

        View halo = new View(h); // the glow around the focused tile
        GradientDrawable hg = new GradientDrawable(); hg.setCornerRadius(px(20)); hg.setColor(0); hg.setStroke(px(10), 0x664AA3FF);
        halo.setBackground(hg); halo.setVisibility(INVISIBLE);
        kPage.addView(halo, at(x - 9, y - 9, K_TW + 18, K_TH + 18));

        FrameLayout tile = new FrameLayout(h);
        tile.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Tile.blend(base, 0xFFFFFFFF, 0.28f), base, Tile.blend(base, 0xFF000000, 0.25f)}) {{ setCornerRadius(px(14)); }});
        Ui.clip(tile, px(14));
        if (art != null) {
            ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setImageDrawable(art);
            if (real) { // a modern flat banner made to look 2013: richer colour and a touch more contrast, then the glass on top
                android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix(); cm.setSaturation(1.25f);
                float k = 1.08f, o = -0.04f * 255; cm.postConcat(new android.graphics.ColorMatrix(new float[]{k,0,0,0,o, 0,k,0,0,o, 0,0,k,0,o, 0,0,0,1,0}));
                iv.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            }
            tile.addView(iv, new LayoutParams(-1, -1));
        } else if (iconArt != null) { // the app's own icon, large and centred, as the 2013 tiles carried a logo
            ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setImageDrawable(iconArt);
            tile.addView(iv, new LayoutParams(px(104), px(104), Gravity.CENTER));
        } else if (glyph != 0) {
            ImageView iv = new ImageView(h); iv.setImageResource(glyph); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            iv.setElevation(px(3)); iv.setOutlineProvider(null);
            ImageView sh = new ImageView(h); sh.setImageResource(glyph); sh.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sh.setImageTintList(android.content.res.ColorStateList.valueOf(0x59000000)); sh.setTranslationY(px(3));
            tile.addView(sh, new LayoutParams(px(84), px(84), Gravity.CENTER));
            tile.addView(iv, new LayoutParams(px(84), px(84), Gravity.CENTER));
        }
        if (a != null && a.module != null && !isInstalled(a)) tile.setAlpha(0.55f); // a built-in module not installed yet: dimmed, OK installs it
        View gloss = new View(h); gloss.setBackground(new KGloss()); // the 2013 sheen and bevel, drawn for ONCE
        tile.addView(gloss, new LayoutParams(-1, -1));
        tile.setTag(a == null ? "k:" + it : "g:" + a.pkg);
        focusable(tile, -1, click, f -> {
            halo.setVisibility(f ? VISIBLE : INVISIBLE);
            if (f) { kScroll(row); kFillShelf(shelfKey); }
        }, false);
        if (a != null) tile.setOnLongClickListener(v -> { h.openSheet(new Sheets.AppMenu(h, a, null)); return true; }); // take off, move, app info
        tile.setForegroundGravity(Gravity.FILL);
        GradientDrawable ring2 = new GradientDrawable(); ring2.setCornerRadius(px(14)); ring2.setColor(0); ring2.setStroke(px(5), K_BLUE);
        tile.setOnFocusChangeListener(chain(tile.getOnFocusChangeListener(), (v, f) -> v.setForeground(f ? ring2 : null)));
        kPage.addView(tile, at(x, y, K_TW, K_TH));
        TextView l = tv(label, 24, 700, 0xFFFFFFFF); l.setGravity(Gravity.CENTER);
        l.setShadowLayer(px(3), 0, px(1), 0xCC000000);
        kPage.addView(l, at(x - 10, y + K_TH + 12, K_TW + 20, -1));
        if (primary == null) primary = tile;
    }

    /** ONCE's games (Karkade): the green tile, where the 2013 menu had Computers. */
    private static boolean kGames(Home.App a) {
        return a.module == AppInstaller.KARKADE || a.builtin && a.game || a.label != null && a.label.toLowerCase(Locale.ROOT).contains("karkade");
    }

    /** ONCE's Music, installed or not (once installed HomeDock drops the module, so the built-in marker decides). */
    private static boolean kMusic(Home.App a) { return a.module == AppInstaller.ONMUSIC || a.builtin && !a.game && !kGames(a); }

    private boolean isInstalled(Home.App a) { return a.module == null || a.module.installedPkg(h) != null; }

    /** Row 0 shows the Top Shelf; lower rows slide the whole menu up, the row above the focused one at the top. */
    private void kScroll(int row) {
        float ty = row <= 0 ? 0 : -px(K_GRID - 40 + (row - 1) * K_ROW);
        if (kPage.getTranslationY() != ty) kPage.animate().translationY(ty).setDuration(Ui.dur(h, 260)).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /** The Top Shelf: what is on now (ONCE Live and most tiles) or the picked films (the library and Music). */
    private void kFillShelf(String key) {
        List<Trending.Video> posters = h.posters();
        if ("film".equals(key) && posters.isEmpty()) key = "live";
        if (key.equals(kShelfKey) || kShelf == null) return;
        boolean first = kShelfKey == null;
        kShelfKey = key;
        final String k = key;
        Runnable fill = () -> {
            kShelf.removeAllViews();
            TextView title = tv("film".equals(k) ? I18n.get(lang, "tv.v2_picks") : I18n.get(lang, "tv.v2_on_now"), 24, 600, 0xF2FFFFFF);
            title.setShadowLayer(px(3), 0, px(1), 0x99000000);
            kShelf.addView(title, at(110, 30, 1200, -1));
            if ("film".equals(k)) {
                int n = Math.min(7, posters.size());
                float w = 200, hgt = 300, gap = 34, x0 = (1920 - n * w - (n - 1) * gap) / 2f;
                for (int i = 0; i < n; i++) {
                    final int idx = i;
                    ImageView im = new ImageView(h); im.setScaleType(ImageView.ScaleType.CENTER_CROP); im.setBackgroundColor(0xFF2C2C2E);
                    h.loadPoster(im, posters.get(i).thumb, px(w));
                    ImageView rf = new ImageView(h); rf.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    h.loadPoster(rf, posters.get(i).thumb, px(w));
                    kShelfItem(im, rf, x0 + i * (w + gap), 76, w, hgt, "p:" + i, () -> h.openPoster(idx));
                }
            } else if (chans.isEmpty()) { // the channels are still on their way: their places, dimmed, so the shelf is not bare
                float w = 300, hgt = 225, gap = 40, x0 = (1920 - 5 * w - 4 * gap) / 2f;
                for (int i = 0; i < 5; i++) {
                    View ph = new View(h); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(6)); g.setColor(0x26000000); ph.setBackground(g);
                    kShelf.addView(ph, at(x0 + i * (w + gap), 151, w, hgt));
                }
            } else {
                int n = Math.min(5, chans.size());
                float w = 300, hgt = 225, gap = 40, x0 = (1920 - n * w - (n - 1) * gap) / 2f;
                for (int i = 0; i < n; i++) {
                    final LocalTv.Entry e = chans.get(i);
                    kShelfItem(shot(e, w, hgt, 6), shot(e, w, hgt, 6), x0 + i * (w + gap), 151, w, hgt, "s:" + i, () -> open(e));
                }
            }
            kShelf.setAlpha(0f); kShelf.animate().alpha(1f).setDuration(Ui.dur(h, 220)).start();
        };
        if (first) fill.run(); else kShelf.animate().alpha(0f).setDuration(Ui.dur(h, 120)).withEndAction(fill).start();
    }

    /** A Top Shelf item with its reflection on the shelf's glossy floor. */
    private void kShelfItem(View card, View mirror, float x, float y, float w, float hgt, String tag, Runnable click) {
        FrameLayout clip = new FrameLayout(h); clip.setClipChildren(true); clip.setClipToOutline(true);
        clip.setOutlineProvider(android.view.ViewOutlineProvider.BOUNDS);
        mirror.setScaleY(-1f); mirror.setAlpha(0.22f); mirror.setPivotY(px(hgt) / 2f);
        clip.addView(mirror, new LayoutParams(px(w), px(hgt)));
        View fade = new View(h); fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xFF1A1B1D}));
        clip.addView(fade, new LayoutParams(-1, -1));
        kShelf.addView(clip, at(x, y + hgt + 4, w, Math.min(70, K_SHELF - y - hgt - 6)));
        card.setTag(tag);
        View halo = new View(h); GradientDrawable hg = new GradientDrawable(); hg.setCornerRadius(px(12)); hg.setColor(0); hg.setStroke(px(10), 0x664AA3FF);
        halo.setBackground(hg); halo.setVisibility(INVISIBLE);
        kShelf.addView(halo, at(x - 9, y - 9, w + 18, hgt + 18));
        GradientDrawable ring2 = new GradientDrawable(); ring2.setCornerRadius(px(6)); ring2.setColor(0); ring2.setStroke(px(5), K_BLUE);
        focusable(card, -1, click, f -> { halo.setVisibility(f ? VISIBLE : INVISIBLE); card.setForeground(f ? ring2 : null); if (f) kScroll(0); }, false);
        kShelf.addView(card, at(x, y, w, hgt));
    }

    /** The 2013 tile finish: a curved glassy highlight over the top half, a light rim on top, a darker rim below. */
    private final class KGloss extends Drawable {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final android.graphics.Path path = new android.graphics.Path();
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds(); float w = b.width(), hh = b.height(), r = px(14);
            path.reset(); // the shine: down to just under half, its lower edge a shallow arc
            path.moveTo(0, 0); path.lineTo(w, 0); path.lineTo(w, hh * 0.46f);
            path.quadTo(w * 0.5f, hh * 0.58f, 0, hh * 0.46f); path.close();
            p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(0xFFFFFFFF);
            p.setShader(new android.graphics.LinearGradient(0, 0, 0, hh * 0.55f, 0x73FFFFFF, 0x14FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(new android.graphics.LinearGradient(0, hh * 0.6f, 0, hh, 0x00000000, 0x40000000, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, hh * 0.6f, w, hh, p); // the lower half falls into shade
            p.setShader(null); p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(px(2));
            p.setColor(0x66FFFFFF); c.drawLine(r, px(1), w - r, px(1), p); // a lit top rim
            p.setColor(0x59000000); c.drawRoundRect(px(1), px(1), w - px(1), hh - px(1), r, r, p); // the bevel's dark outline
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** The Top Shelf's light: silver at the top, a spotlight over the posters, darkening into the black floor. */
    private final class KShelfBg extends Drawable {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds(); float w = b.width(), hh = b.height();
            if (w <= 0 || hh <= 0) return; // drawn before it has a size: a gradient of radius 0 throws
            p.setColor(0xFFFFFFFF); // full alpha: the edge line below leaves the paint translucent
            p.setShader(new android.graphics.LinearGradient(0, 0, 0, hh, new int[]{0xFF9EA2A8, 0xFF6C7076, 0xFF2A2C30, 0xFF000000}, new float[]{0f, 0.45f, 0.85f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(new android.graphics.RadialGradient(w * 0.5f, hh * 0.42f, w * 0.48f, 0x40FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(null); p.setColor(0x26FFFFFF); c.drawRect(0, hh - px(2), w, hh, p); // the shelf's edge
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    // ================================================================== v1: each look's calm Home (content first off)

    /** A glyph for an app in the look's own language: the brand glyph, else the app's own picture. */
    private ImageView glyphFor(Home.App a, int tint, float pad) {
        ImageView iv = new ImageView(h); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ThemeArt.Brand b = ThemeArt.on(h) ? ThemeArt.brand(a) : null;
        if (a == null) { iv.setImageResource(R.drawable.ic_layout_grid); iv.setImageTintList(android.content.res.ColorStateList.valueOf(tint)); }
        else if (b != null) { if (b.art != null) iv.setImageDrawable(new Pack.Mark(h, b.art, tint)); else { iv.setImageResource(b.glyph); iv.setImageTintList(android.content.res.ColorStateList.valueOf(tint)); } }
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
        SimpleDateFormat f = new SimpleDateFormat(Acct.hm(h), Locale.ROOT); f.setTimeZone(Prayer.tz(h));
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
            if (lift) { // Material Flow: Android's expressive spring; other looks a plain ease
                android.view.ViewPropertyAnimator an = x.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f);
                if ("material".equals(look) && f) an.setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).setDuration(Ui.dur(h, Ui.MED)); else an.setDuration(Ui.dur(h, Ui.FAST));
                an.start();
            }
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
        boolean flow = "material".equals(look);
        TextView t = tv(label, flow ? 31 : 24, on ? 700 : 500, on ? Ui.ON_PRIMARY : 0xE6FFFFFF);
        t.setPadding(px(flow ? 34 : 28), 0, px(flow ? 34 : 28), 0); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackground(on ? round(Ui.PRIMARY, 999) : null);
        t.setTag(tag);
        focusable(t, 999, click == null ? () -> { } : click, f -> { if (f) scrollBody(0); }, false);
        tabs.addView(t, new LinearLayout.LayoutParams(-2, px(flow ? 72 : 64)));
    }

    private void roundIcon(LinearLayout parent, int icon, String tag, int size, int fill, int tint, Runnable click) {
        FrameLayout b = new FrameLayout(h);
        if (fill != 0) b.setBackground(oval(fill));
        ImageView glyph = Ui.icon(h, icon, 0, tint);
        b.addView(glyph, new LayoutParams(px(size * 0.42f), px(size * 0.42f), Gravity.CENTER));
        if (icon == R.drawable.ic_user && !h.guest() && !h.kids()) Avatar.load(h, bm -> { // the viewer's own photo, with a rim of the button's colour
            ImageView ph = new ImageView(h);
            ph.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ph.setBackground(oval(0xFF000000)); ph.setClipToOutline(true); // outline from the oval
            ph.setImageBitmap(bm);
            b.addView(ph, new LayoutParams(px(size * 0.86f), px(size * 0.86f), Gravity.CENTER));
            glyph.setVisibility(View.GONE);
        });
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

    /** The channel's logo in the middle of [into], and its last captured frame over it when there is one. */
    private void picture(FrameLayout into, LocalTv.Entry e, float lw, float lh, float w, int ink) {
        ImageView logo = new Flow.Logo(h, px(14));
        TextView fb = tv("", 54, 800, ink); fb.setGravity(Gravity.CENTER);
        into.addView(fb, new LayoutParams(-1, -1));
        into.addView(logo, new LayoutParams(px(lw), px(lh), Gravity.CENTER));
        Ui.bindLogo(e.getChannel().getLogo(), logo, fb, e.getName());
        ImageView snap = new ImageView(h); snap.setScaleType(ImageView.ScaleType.CENTER_CROP);
        into.addView(snap, new LayoutParams(-1, -1));
        String url = e.getChannel().getUrl(); int width = px(w);
        Net.local.execute(() -> { Bitmap b = snapshot(url, width); if (b != null) snap.post(() -> snap.setImageBitmap(b)); }); // decoded off the UI thread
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
