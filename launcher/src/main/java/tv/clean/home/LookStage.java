package tv.clean.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;
import tv.clean.home.theme.Part;

/** A Home look or an ONCE Live layout as a live picture: the viewer's own background, clock, apps and channels, drawn in that
 *  look. One view and a few small bitmaps for each, nothing is started or saved. Used by [LookPicker] and Settings. */
final class LookStage extends View {
    /** The settings to draw with: the saved ones, or a choice that is not saved yet. */
    interface Look { String s(String key, String dflt); boolean b(String key, boolean dflt); }

    final Home h; final String id; final boolean live, open;
    final Look look;
    private final String lang;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF(); private final Rect src = new Rect();
    private final LookPreview sketch; // the viewer's own theme, and the looks that can't be picked yet
    private Bitmap bg; private String bgOf = "";
    private Canvas c; private float u, big; private String font;

    private static final List<Bitmap> BANNERS = new ArrayList<>(), SQUARES = new ArrayList<>(); // the first apps on Home, small
    private static final List<String> NAMES = new ArrayList<>();
    private static String appsOf = "";

    LookStage(Home h, String id, boolean live, Look look) {
        super(h);
        this.h = h; this.id = id; this.live = live; this.look = look; lang = TvViewer.get(h).getLanguage();
        open = live || "own".equals(id) || Cfg.styleOpen(id);
        sketch = "own".equals(id) ? new LookPreview(Skin.mine(h)) : open ? null : new LookPreview(id);
        apps(); refresh();
    }

    /** A setting changed: read the background again when it is another one. */
    void refresh() {
        invalidate();
        if (live || sketch != null) return;
        String variant = variant(), pick = look.s("home:wall_pick", "theme"); boolean wall = "wall".equals(look.s("clean_bg", "wall"));
        if (h.guest() || h.kids()) pick = "theme";
        String want = variant + "/" + pick + "/" + wall, from = pick;
        if (want.equals(bgOf)) return;
        bgOf = want;
        if ("classic".equals(id) || "nothing".equals(id)) return; // no photo in these
        Net.local.execute(() -> {
            Bitmap b = Hero.preview(h, id, variant, wall, from, 480, 270);
            h.ui.post(() -> { if (want.equals(bgOf)) { bg = b; invalidate(); } });
        });
    }

    private String variant() { return look.s("variant_" + id, "default"); }
    private boolean part(Part q) { return look.b("part_" + id + "_" + q.key, tv.clean.home.theme.Theme.of(id).defaults().contains(q)); }

    private void apps() {
        List<Home.App> l = new ArrayList<>(h.dock.subList(0, Math.min(8, h.dock.size())));
        StringBuilder k = new StringBuilder(Pack.sig(h)); for (Home.App a : l) k.append(a.pkg).append(' ');
        if (k.toString().equals(appsOf)) return;
        appsOf = k.toString(); String mine = appsOf;
        Net.local.execute(() -> {
            List<Bitmap> ban = new ArrayList<>(), sq = new ArrayList<>(); List<String> names = new ArrayList<>();
            for (Home.App a : l) try {
                Drawable raw = HomeDock.rawIcon(h, h.getPackageManager(), a);
                sq.add(shot(Tile.square(h, raw == null ? a.banner : raw), 72, 72));
                Drawable d = a.real != null ? a.real : a.icon || a.banner == null ? ThemeArt.drawn(h, a, HomeDock.ownIcon(h, h.getPackageManager(), a), 1f) : a.banner;
                ban.add(shot(d, 144, 81)); names.add(a.label);
            } catch (RuntimeException | OutOfMemoryError ignored) { }
            h.ui.post(() -> {
                if (!mine.equals(appsOf)) return;
                BANNERS.clear(); BANNERS.addAll(ban); SQUARES.clear(); SQUARES.addAll(sq); NAMES.clear(); NAMES.addAll(names);
                invalidate();
            });
        });
    }

    /** Drawn on a copy: the same drawable is on Home, with its own bounds. */
    private static Bitmap shot(Drawable d, int w, int hgt) {
        Bitmap b = Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888);
        if (d == null) return b;
        Drawable x = d.getConstantState() == null ? d : d.getConstantState().newDrawable().mutate();
        Rect was = new Rect(x.getBounds()); x.setBounds(0, 0, w, hgt); x.draw(new Canvas(b)); x.setBounds(was);
        return b;
    }

    // ------------------------------------------------------------------ drawing, on a grid of 160 x 90

    @Override protected void onDraw(Canvas canvas) {
        c = canvas; u = getWidth() / 160f;
        String size = look.s("text_size", "normal"); big = "xlarge".equals(size) ? 1.3f : "large".equals(size) ? 1.15f : 1f;
        font = look.s("ui_font", "minimal".equals(id) || "nothing".equals(id) || "material".equals(id) ? "outfit" : "quicksand");
        if (sketch != null) { sketch.setBounds(0, 0, getWidth(), getHeight()); sketch.draw(canvas); if (!open) box(0, 0, 160, 90, 0, 0x99000000); return; }
        switch (id) {
            case "material": material(); break;
            case "classic": classic(); break;
            case "minimal": clean(); break;
            case "nothing": nothing(); break;
            case "modern": modern(); break;
            case "grid": grid(); break;
            case "simple": simple(); break;
            default: tvos();
        }
    }

    private void tvos() {
        wall(0xFF0B1026);
        shade(0, 45, 160, 90, 0x00000000, 0x80000000);
        Calendar now = now();
        if (part(Part.GREETING)) {
            text(date(now).toUpperCase(Locale.forLanguageTag(lang)), 9.5f, 21.5f, 2, 600, 0xCCFFFFFF, 90);
            text(hello(now), 9.5f, 29.5f, 6.2f, 600, 0xFFFFFFFF, 100);
        }
        circle(129, 8, 3, 0x66101014); circle(137, 8, 3, 0xFF3B82C4);
        if (part(Part.CLOCK)) textR(clock(now), 151, 9.8f, 4.2f, 400, 0xFFFFFFFF);
        int n = Math.min(4, Math.max(BANNERS.size(), 1)); float w = 20.5f, gap = 2.4f, all = n * w + (n - 1) * gap, x = 80 - all / 2;
        float y = 71;
        if (part(Part.WIDGETS)) { box(121, 16, 30, 15, 3, 0x59101014); text("27°", 125, 25, 6, 600, 0xFFFFFFFF, 20); box(121, 33, 30, 15, 3, 0x59101014); text(date(now), 124, 41.5f, 2.2f, 600, 0xFFFFFFFF, 24); }
        if (part(Part.HERO) && !NAMES.isEmpty()) { text(NAMES.get(0), 9.5f, 48, 5, 600, 0xFFFFFFFF, 80); box(9.5f, 52, 17, 6.4f, 3.2f, 0xFFFFFFFF); textC(I18n.get(lang, "tv.open"), 18, 56.2f, 2.3f, 600, 0xFF1C1613, 15); }
        box(x - 3, y - 3, all + 6, w * 9 / 16 + 6, 3, 0x8C15161C);
        for (int i = 0; i < n; i++) picture(BANNERS, i, x + i * (w + gap), y, w, w * 9 / 16, 1.8f, i == 0);
    }

    private void material() {
        if (bg == null || "theme".equals(look.s("home:wall_pick", "theme"))) { box(0, 0, 160, 90, 0, Flow.BG); if (bg != null) image(bg, 0, 0, 160, 90, 0); } else image(bg, 0, 0, 160, 90, 0);
        text("ONCE", 11.5f, 8, 2.7f, 600, Flow.TEXT, 20);
        box(27, 2.8f, 67, 8, 4, 0x33FFFFFF); box(28, 3.8f, 19.5f, 6, 3, Flow.LILAC);
        String[] tabs = {"tv.v2_for_you", "tv.mh_tab_media", "tv.mh_tab_apps", "tv.v2_library"};
        for (int i = 0; i < 4; i++) textC(I18n.get(lang, tabs[i]), 37.7f + i * 16, 7.8f, 2.2f, 600, i == 0 ? Flow.ON_LILAC : Flow.TEXT, 14.5f);
        Calendar now = now();
        circle(136, 6.8f, 2.9f, 0xFF3B82C4); if (part(Part.CLOCK)) textR(clock(now), 152, 8, 3.6f, 600, Flow.TEXT);
        float up = part(Part.HERO) ? 0 : -35;
        if (up == 0) {
            LocalTv.Entry e = channel(0);
            box(8, 12.5f, 144, 32, 4, 0xFF5A4A2C); shade(60, 12.5f, 152, 44.5f, 0x00B08E52, 0x99B08E52);
            box(13.5f, 15.5f, 18, 3.8f, 1.9f, Flow.LIVE); textC("LIVE", 22.5f, 18.1f, 1.9f, 700, 0xFFFFFFFF, 16);
            text(e == null ? "ONCE" : e.getName(), 13.5f, 27, 7, 600, 0xFFFFFFFF, 74);
            box(13, 34, 24, 8, 4, Flow.LILAC); textC(I18n.get(lang, "home.watch"), 25, 38.8f, 2.3f, 600, Flow.ON_LILAC, 21);
            circle(126, 28.5f, 13, 0xFFFFF1DC); logo(e, 117, 23.5f, 18, 10);
        }
        float y = 51 + up;
        for (int i = 0; i < 4; i++) picture(BANNERS, i, 8 + i * 22.4f, y, 20.5f, 11.5f, 2.6f, i == 0);
        box(97.6f, y, 9.5f, 11.5f, 2.6f, 0x33FFFFFF);
        int[] tone = {0xFF6E3F2C, 0xFF6A2C55, 0xFF1F6B7A, 0xFF59306B};
        if (part(Part.CHANNELS) || up < 0) for (int i = 0; i < 4; i++) { box(8 + i * 36.4f, y + 18.5f, 34.6f, 20, 3, tone[i]); LocalTv.Entry e = channel(i + 1); logo(e, 11 + i * 36.4f, y + 21, 9, 6); text(name(e), 11 + i * 36.4f, y + 32, 2.4f, 600, 0xFFFFFFFF, 29); }
    }

    private void classic() {
        String v = variant();
        int top = "black".equals(v) ? 0xFF1B1B1D : "blue".equals(v) ? 0xFF2F5D92 : "linen".equals(v) ? 0xFF8E8A82 : 0xFFA7A9AD, low = "blue".equals(v) ? 0xFF0C2140 : 0xFF000000;
        box(0, 0, 160, 90, 0, low); shade(0, 0, 160, 38, top, "blue".equals(v) ? 0xFF16345C : 0xFF141416);
        text(I18n.get(lang, "tv.v2_on_now"), 9, 5, 2.2f, 500, 0xE6FFFFFF, 60);
        if (part(Part.CLOCK)) textR(clock(now()), 151, 5.4f, 2.8f, 500, 0xFFFFFFFF);
        if (part(Part.CHANNELS)) for (int i = 0; i < 5; i++) { float x = 11 + i * 28.3f; box(x, 12.5f, 25, 18.5f, 0.8f, 0xFF16202C); logo(channel(i), x + 6, 18, 13, 7.5f); box(x, 31.3f, 25, 4, 0.8f, 0x22FFFFFF); }
        for (int i = 0; i < 8; i++) {
            float x = 9 + (i % 5) * 29.4f, y = 43 + (i / 5) * 19.6f;
            if (i >= Math.max(1, BANNERS.size())) break;
            picture(BANNERS, i, x, y, 24.6f, 13.8f, 1.2f, i == 0);
            if (i < NAMES.size()) textC(NAMES.get(i), x + 12.3f, y + 16.8f, 2 * big, 600, 0xFFFFFFFF, 27);
        }
    }

    private void clean() {
        String v = variant(); boolean light = "light".equals(v); int ink = light ? 0xFF17171A : 0xFFFFFFFF;
        wall(light ? 0xFFF4F1EA : 0xFF0A0A0B);
        if (!light) shade(0, 40, 160, 90, 0x00000000, 0x66000000);
        Calendar now = now();
        if (look.b("min_greet", true)) textC(hello(now), 80, 8, 2.7f, 500, ink, 90);
        textC(clock(now), 80, 26.5f, 21, 300, ink, 120);
        textC(date(now) + (look.b("min_weather", true) ? "  ·  27°" : ""), 80, 34, 2.6f, 500, ink, 110);
        circle(150, 8, 3.2f, light ? 0x14000000 : 0x40FFFFFF);
        if (look.b("clean_sports", true)) { box(51, 58, 58, 5, 2.5f, light ? 0x14000000 : 0x59101014); textC(I18n.get(lang, "tv.clean_sports"), 80, 61.3f, 2.1f, 600, ink, 50); }
        int n = Math.min(7, SQUARES.size()); float s = 9.8f, gap = 2.2f, all = n * s + (n - 1) * gap, x = 80 - all / 2;
        box(x - 3, 70, all + 6, s + 5.4f, 4, light ? 0x14000000 : 0x59101014);
        for (int i = 0; i < n; i++) picture(SQUARES, i, x + i * (s + gap), 72.7f, s, s, s * 0.25f, i == 0);
    }

    /** Nothing: the round clock, the date and the next prayer, four short cuts and a row of round icons. */
    private void nothing() {
        boolean light = "light".equals(variant()), mono = look.b("clean_mono", true); tech.kousozo.tahoetv.core.MyTheme t = tech.kousozo.tahoetv.core.MyTheme.nothing(light);
        int ink = t.getText(), card = t.getSurface(), red = t.getAccent(), page = t.getBase().get(0); Calendar now = now();
        box(0, 0, 160, 90, 0, page);
        dots(clock(now), 8, 11.5f, 6, ink, 40, 0); if (look.b("min_greet", true)) text(hello(now), 30, 11, 2.5f, 500, Ui.a(0xB3, ink), 70);
        circle(149, 9, 3, card);
        circle(26.3f, 35, 18.3f, card);
        double hr = Math.toRadians((now.get(Calendar.HOUR) + now.get(Calendar.MINUTE) / 60f) * 30), mr = Math.toRadians(now.get(Calendar.MINUTE) * 6);
        for (int i = 0; i < 12; i++) { double a = Math.toRadians(i * 30); circle(26.3f + 15.6f * (float) Math.sin(a), 35 - 15.6f * (float) Math.cos(a), i % 3 == 0 ? 0.6f : 0.35f, Ui.a(0x99, ink)); }
        hand(26.3f, 35, hr, 8, 1.3f, ink); hand(26.3f, 35, mr, 12.5f, 0.8f, ink); circle(26.3f, 35, 1, red);
        box(47, 16.7f, 36.6f, 36.6f, 4.6f, card); dots(format(now, "EEEE"), 50, 22, 3, ink, 30, 0); circle(79.5f, 21, 0.8f, red);
        dots(format(now, "d"), 50, 40, 16, ink, 32, 0); text(format(now, "MMMM yyyy"), 50, 46, 2.2f, 500, Ui.a(0xB3, ink), 31);
        box(86, 16.7f, 36.6f, 36.6f, 4.6f, card); Object[] n = look.b("min_prayer", true) ? Prayer.next(h) : null;
        dots(n == null ? "27°" : String.valueOf(n[0]), 89, 24, 3.4f, ink, 31, 0); if (n != null) dots(clock(at((Long) n[1])), 89, 37, 8, ink, 32, 0);
        for (int i = 0; i < 5; i++) circle(90 + i * 4, 48, 0.8f, i == 3 ? red : Ui.a(i < 3 ? 0x55 : 0xCC, ink));
        for (int i = 0; i < 4; i++) { box(125, 16.7f + i * 9.4f, 27, 8.4f, 4.2f, i == 3 ? ink : card); circle(129.4f, 20.9f + i * 9.4f, 1.1f, i == 3 ? page : ink); box(133, 20.2f + i * 9.4f, 13, 1.4f, 0.7f, Ui.a(0x99, i == 3 ? page : ink)); }
        circle(8.8f, 61.3f, 0.8f, red); dots(NAMES.isEmpty() ? "ONCE" : NAMES.get(0), 11, 62.5f, 3.2f, ink, 60, 0);
        for (int i = 0; i < 9; i++) {
            float x = 8 + i * 16.2f + 5.6f;
            if (i == 0) circle(x, 74.6f, 6.6f, ink); circle(x, 74.6f, 5.8f, card);
            if (i < SQUARES.size()) { android.graphics.ColorMatrix m = new android.graphics.ColorMatrix(); if (mono) { m.setSaturation(0); p.setColorFilter(new android.graphics.ColorMatrixColorFilter(m)); } image(SQUARES.get(i), x - 5.8f, 68.8f, 11.6f, 11.6f, 5.8f); p.setColorFilter(null); }
        }
    }

    private Calendar at(long ms) { Calendar t = now(); t.setTimeInMillis(ms); return t; }
    private void hand(float x, float y, double a, float len, float wide, int color) { p.setShader(null); p.setColor(color); p.setStrokeWidth(wide * u); p.setStrokeCap(Paint.Cap.ROUND); c.drawLine(x * u, y * u, (x + len * (float) Math.sin(a)) * u, (y - len * (float) Math.cos(a)) * u, p); }
    private void dots(String s, float x, float y, float size, int color, float max, float align) { String keep = font; font = "dot"; put(s.toUpperCase(Locale.forLanguageTag(lang)), x, y, size, 400, color, max, align); font = keep; }

    // ONCE Live

    private void modern() {
        box(0, 0, 160, 90, 0, 0xFF0C0B0B);
        text(I18n.get(lang, "tv.guide_title"), 9.5f, 9, 4, 600, 0xFFFFFFFF, 60);
        box(89, 6.5f, 40, 5, 2.5f, 0x1FFFFFFF); box(131, 6.5f, 19.5f, 5, 2.5f, 0x1FFFFFFF);
        LocalTv.Category[] cats = {null, LocalTv.Category.National, LocalTv.Category.Sports, LocalTv.Category.Movies, LocalTv.Category.News, LocalTv.Category.Kids};
        for (int i = 0; i < cats.length; i++) { if (i == 0) box(9.5f, 16, 25, 5.4f, 1.4f, 0x33FFFFFF); text(cats[i] == null ? I18n.get(lang, "tv.guide_all") : cats[i].label(lang), 11, 19.4f + i * 6.4f, 2.2f, 600, i == 0 ? 0xFFFFFFFF : 0xB3FFFFFF, 22); }
        for (int i = 0; i < 8; i++) {
            float y = 16 + i * 9; LocalTv.Entry e = channel(i); boolean f = i == 0;
            box(36.5f, y, 65, 8.2f, 1.4f, f ? 0xFFFFFFFF : 0x12FFFFFF); logo(e, 42, y + 1.6f, 6, 5);
            text(name(e), 49.5f, y + 5, 2.4f, 600, f ? 0xFF15100D : 0xFFFFFFFF, 48);
        }
        box(104, 16, 46.5f, 74, 3, 0x14FFFFFF); LocalTv.Entry e = channel(0);
        box(107, 19, 40.5f, 21, 1.6f, 0xFF23303C); logo(e, 119, 24, 17, 11); if (look.b("live_preview", LivePreview.defaultOn(h))) { box(108.5f, 20.5f, 7, 3, 0.8f, 0xFFD92D20); textC("LIVE", 112, 22.7f, 1.6f, 700, 0xFFFFFFFF, 7); }
        text(name(e), 107, 50, 4.4f, 600, 0xFFFFFFFF, 40);
        box(107, 78, 40.5f, 7, 3.5f, 0xFFFFFFFF); textC(I18n.get(lang, "home.watch"), 127, 82.4f, 2.4f, 600, 0xFF15100D, 36);
        for (int i = 0; i < 3; i++) box(107, 56 + i * 5, i == 2 ? 24 : 40, 1.6f, 0.8f, 0x40FFFFFF);
    }

    private void grid() {
        box(0, 0, 160, 90, 0, 0xFF07080C);
        LocalTv.Entry e = channel(0); box(5.5f, 4, 46.5f, 26, 1.6f, 0xFF23303C); logo(e, 18, 11, 21, 12);
        if (look.b("live_preview", LivePreview.defaultOn(h))) { box(7, 5.5f, 7, 3, 0.8f, 0xFFD92D20); textC("LIVE", 10.5f, 7.7f, 1.6f, 700, 0xFFFFFFFF, 7); }
        text(name(e), 55, 13, 4, 600, 0xFFFFFFFF, 70); box(55, 18, 60, 1.6f, 0.8f, 0x40FFFFFF); box(55, 22, 44, 1.6f, 0.8f, 0x40FFFFFF);
        Calendar now = now(); textR(clock(now), 154, 7, 3, 600, 0xFFFFFFFF);
        now.set(Calendar.MINUTE, now.get(Calendar.MINUTE) / 30 * 30);
        for (int i = 0; i < 4; i++) { text(clock(now), 34 + i * 30.2f, 35, 2, 600, 0xB3FFFFFF, 20); now.add(Calendar.MINUTE, 30); }
        float[][] cut = {{0, 1}, {0, 0.42f, 1}, {0, 0.63f, 1}, {0, 0.3f, 0.78f, 1}, {0, 0.52f, 1}, {0, 0.36f, 1}, {0, 0.7f, 1}, {0, 0.45f, 1}};
        for (int i = 0; i < 8; i++) {
            float y = 37 + i * 6.8f; e = channel(i);
            box(5.5f, y, 27.5f, 6.1f, 0.6f, 0x14FFFFFF); logo(e, 7, y + 1.1f, 4.6f, 4); text(name(e), 13, y + 4, 2, 600, 0xFFFFFFFF, 19);
            for (int j = 0; j + 1 < cut[i].length; j++) { float x = 34 + cut[i][j] * 120, w = (cut[i][j + 1] - cut[i][j]) * 120 - 0.6f; box(x, y, w, 6.1f, 0.6f, i == 0 && j == 0 ? 0xFFFFF6EC : 0x14FFFFFF); box(x + 1.4f, y + 2.2f, Math.min(w - 3, 18), 1.6f, 0.8f, i == 0 && j == 0 ? 0x9915100D : 0x40FFFFFF); }
        }
        box(43, 33.5f, 0.3f, 56, 0, 0xCCFFFFFF);
    }

    private void simple() {
        shade(0, 0, 160, 90, 0xFF2D5876, 0xFF16222B); LocalTv.Entry e = channel(0);
        logo(e, 60, 26, 40, 23); shade(0, 50, 160, 90, 0x00000000, 0xF2000000);
        box(6.5f, 73.5f, 8.5f, 10, 2, 0xFFFFF6EC); textC("1", 10.7f, 80.3f, 5.4f, 700, 0xFF15100D, 8);
        text(name(e), 18.5f, 79, 6, 600, 0xFFFFFFFF, 90); box(18.5f, 82.5f, 30, 1.8f, 0.9f, 0x66FFFFFF);
        textR("CH+", 153, 76, 3, 600, 0xFFFFFFFF); textR("CH−", 153, 81, 3, 600, 0xFFFFFFFF); textR("OK", 153, 86, 2.4f, 600, 0xB3FFFFFF);
    }

    // ------------------------------------------------------------------ pieces

    private void wall(int color) { box(0, 0, 160, 90, 0, color); if (bg != null) image(bg, 0, 0, 160, 90, 0); }

    private void box(float x, float y, float w, float hgt, float rad, int color) { p.setShader(null); p.setColor(color); r.set(x * u, y * u, (x + w) * u, (y + hgt) * u); c.drawRoundRect(r, rad * u, rad * u, p); }
    private void circle(float x, float y, float rad, int color) { p.setShader(null); p.setColor(color); c.drawCircle(x * u, y * u, rad * u, p); }
    private void shade(float x0, float y0, float x1, float y1, int a, int b) { p.setColor(0xFFFFFFFF); p.setShader(new LinearGradient(x0 * u, y0 * u, x0 > 0 ? x1 * u : x0 * u, x0 > 0 ? y0 * u : y1 * u, a, b, Shader.TileMode.CLAMP)); r.set(x0 * u, y0 * u, x1 * u, y1 * u); c.drawRect(r, p); p.setShader(null); }

    /** [b] fills the box, cut at the edges, never stretched. */
    private void image(Bitmap b, float x, float y, float w, float hgt, float rad) {
        float k = Math.max(w / b.getWidth(), hgt / b.getHeight()); int sw = Math.round(w / k), sh = Math.round(hgt / k), sx = (b.getWidth() - sw) / 2, sy = (b.getHeight() - sh) / 2;
        src.set(sx, sy, sx + sw, sy + sh); r.set(x * u, y * u, (x + w) * u, (y + hgt) * u); p.setColor(0xFFFFFFFF); p.setShader(null);
        if (rad <= 0) { c.drawBitmap(b, src, r, p); return; }
        c.save(); android.graphics.Path cut = new android.graphics.Path(); cut.addRoundRect(r, rad * u, rad * u, android.graphics.Path.Direction.CW); c.clipPath(cut); c.drawBitmap(b, src, r, p); c.restore();
    }

    private void picture(List<Bitmap> l, int i, float x, float y, float w, float hgt, float rad, boolean focused) {
        if (focused) box(x - 0.7f, y - 0.7f, w + 1.4f, hgt + 1.4f, rad + 0.7f, "classic".equals(id) ? 0xFF3E8BE4 : "material".equals(id) ? Flow.LILAC : 0xFFFFFFFF);
        if (i < l.size()) image(l.get(i), x, y, w, hgt, rad); else box(x, y, w, hgt, rad, 0x33FFFFFF);
    }

    private static LocalTv.Entry channel(int i) { List<LocalTv.Entry> l = Live.cached; return l == null || i >= l.size() ? null : l.get(i); }
    private String name(LocalTv.Entry e) { return e == null ? "" : e.getName(); }

    private void logo(LocalTv.Entry e, float x, float y, float w, float hgt) {
        String url = e == null ? null : e.getChannel().getLogo(); Bitmap b = url == null ? null : Logos.cached(url);
        if (b == null) {
            box(x, y, w, hgt, 1, 0x33FFFFFF);
            if (url != null && asked.add(url)) Logos.fetchAsync(url, got -> invalidate());
            return;
        }
        float k = Math.min(w / b.getWidth(), hgt / b.getHeight()), dw = b.getWidth() * k, dh = b.getHeight() * k;
        r.set((x + (w - dw) / 2) * u, (y + (hgt - dh) / 2) * u, (x + (w + dw) / 2) * u, (y + (hgt + dh) / 2) * u); p.setColor(0xFFFFFFFF); c.drawBitmap(b, null, r, p);
    }
    private final java.util.Set<String> asked = new java.util.HashSet<>();

    private void text(String s, float x, float y, float size, int wght, int color, float max) { put(s, x, y, size, wght, color, max, 0); }
    private void textC(String s, float x, float y, float size, int wght, int color, float max) { put(s, x, y, size, wght, color, max, 0.5f); }
    private void textR(String s, float x, float y, float size, int wght, int color) { put(s, x, y, size, wght, color, 60, 1); }

    private void put(String s, float x, float y, float size, int wght, int color, float max, float align) {
        if (s == null || s.isEmpty()) return;
        Typeface f = Ui.font(h, font, wght); tp.setTypeface(f); tp.setColor(color); tp.setTextSize(size * u * (size < 8 ? Math.min(big, 1.15f + (big - 1) * 0.3f) : 1));
        String t = android.text.TextUtils.ellipsize(s, new android.text.TextPaint(tp), max * u, android.text.TextUtils.TruncateAt.END).toString();
        c.drawText(t, x * u - tp.measureText(t) * align, y * u, tp);
    }

    private Calendar now() { return Calendar.getInstance(Prayer.tz(h)); }
    private String clock(Calendar t) { return format(t, Acct.clockPattern(h, false)); }
    private String date(Calendar t) { return format(t, "EEEE, d MMMM"); }
    private String format(Calendar t, String pattern) { SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.forLanguageTag(lang)); f.setTimeZone(t.getTimeZone()); return f.format(new Date(t.getTimeInMillis())); }
    private String hello(Calendar t) { String g = "kids".equals(variant()) ? I18n.get(lang, "tv.greet_kids") : I18n.greeting(lang, t.get(Calendar.HOUR_OF_DAY)), n = Cfg.s(h, "user_name", R.string.user_name); return n.isEmpty() || "kids".equals(variant()) ? g : g + ", " + n; }
}
