package tv.clean.home;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import java.util.Locale;
import tv.clean.home.theme.Variant;

/** App pictures redrawn in each look's own icon language (the Figma theme drafts): wide colour banners with a glyph
 *  and the name (tvOS), tonal circles (Material), glossy tiles (Classic), squircles (Ringkas, Mac) and line glyphs
 *  on dark squares (Clean). Known apps get their brand colour and a glyph; the rest keep their own icon in the look's
 *  shape. Settings → Display can switch back to the apps' own banners (pref "app_art" = "own"). */
final class ThemeArt {
    private ThemeArt() {}

    /** A known app: its brand colour, the glyph that stands for it, and the glyph's colour on that brand colour. */
    static final class Brand {
        final int color, glyph, ink;
        Brand(int color, int glyph, int ink) { this.color = color; this.glyph = glyph; this.ink = ink; }
    }

    static boolean on(Context c) { return !"own".equals(Cfg.p(c).getString("app_art", "theme")) && !TvViewer.simpleMode(c); }

    static Brand brand(Home.App a) {
        if (a == null) return null;
        String p = a.pkg == null ? "" : a.pkg.toLowerCase(Locale.ROOT), l = a.label == null ? "" : a.label.toLowerCase(Locale.ROOT);
        if (LiveTv.PKG.equals(a.pkg)) return new Brand(0xFF8A5A3B, R.drawable.ic_tv, 0xFFFFFFFF);
        if (p.contains("youtube") || l.contains("youtube")) return new Brand(0xFFE62117, R.drawable.ic_play, 0xFFFFFFFF);
        if (p.contains("netflix")) return new Brand(0xFF141414, R.drawable.ic_film, 0xFFE50914);
        if (p.contains("spotify")) return new Brand(0xFF1DB954, R.drawable.ic_music, 0xFFFFFFFF);
        if (l.contains("karkade")) return new Brand(0xFF4FA9E8, R.drawable.ic_smile, 0xFFFFFFFF);
        if (p.contains("vidio")) return new Brand(0xFFE53935, R.drawable.ic_play, 0xFFFFFFFF);
        if (p.contains("amazon.avod") || p.contains("primevideo") || l.contains("prime video")) return new Brand(0xFF1A98FF, R.drawable.ic_film, 0xFFFFFFFF);
        if (p.contains("disney") || l.contains("disney")) return new Brand(0xFF1B3A8C, R.drawable.ic_star, 0xFFFFFFFF);
        if (p.contains("browser") || p.contains("chrome") || p.contains("firefox") || l.contains("browser")) return new Brand(0xFF3D7BE0, R.drawable.ic_globe, 0xFFFFFFFF);
        if (p.endsWith(".settings") || p.contains("tvsettings")) return new Brand(0xFF8E8E93, R.drawable.ic_settings, 0xFFFFFFFF);
        if (a.builtin && !a.game || l.equals("music") || p.contains("music")) return new Brand(0xFFE5566B, R.drawable.ic_music, 0xFFFFFFFF);
        return null;
    }

    /** Redraws the app's picture for the current look (Mac and Ringkas always get an icon; unknown apps there keep theirs). */
    static void apply(Home h, PackageManager pm, Home.App a) {
        String look = Cfg.p(h).getString("home_style", "tvos");
        boolean icons = Home.iconLook(h) && !TvViewer.simpleMode(h);
        Brand b = on(h) ? brand(a) : null;
        if ("material".equals(look) && !TvViewer.simpleMode(h)) { // Material Flow (Pixel): every app's real icon in a Material 3 Expressive shape
            if (!a.icon) a.real = a.banner; // its own TV banner, for the brand pills
            a.banner = Flow.icon(h, HomeDock.rawIcon(h, pm, a), a.pkg == null ? 0 : a.pkg.hashCode()); a.icon = true;
            a.color = Ui.average(a.banner);
            return;
        }
        if (b == null) { if (icons) HomeDock.iconize(h, pm, a, "compact".equals(look) ? 0.30f : 0.225f); return; } // Mac and Ringkas show every app as an icon (their look), in their own corner radius
        switch (look) {
            case "mac": a.banner = squircle(h, b, 0.225f); a.icon = true; break;
            case "compact": a.banner = squircle(h, b, 0.30f); a.icon = true; break;
            case "material": a.banner = tonal(h, b); a.icon = true; break;
            case "classic": a.banner = glossy(h, b); a.icon = false; break;
            case "minimal": a.banner = line(h, b, a.label, Variant.light(h)); a.icon = false; break;
            default: a.banner = wide(h, b, a.label); a.icon = false; break;
        }
        a.color = b.color;
    }

    // ------------------------------------------------------------------ the shapes

    /** Mac / Ringkas: a squircle in the brand colour, lighter at the top, with a soft sheen and a white glyph. */
    static Drawable squircle(Context c, Brand b, float radius) {
        int S = 192; float pad = S * 0.06f, r = (S - 2 * pad) * radius;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        RectF sq = new RectF(pad, pad, S - pad, S - pad);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, pad, 0, S - pad, Tile.blend(b.color, 0xFFFFFFFF, 0.22f), Tile.blend(b.color, 0xFF000000, 0.22f), Shader.TileMode.CLAMP));
        cv.drawRoundRect(sq, r, r, bg);
        Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen.setShader(new LinearGradient(0, pad, 0, S / 2f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawRoundRect(sq, r, r, sheen);
        glyph(c, cv, b.glyph, b.ink, S / 2f, S / 2f, S * 0.40f);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(2); rim.setColor(0x33FFFFFF);
        cv.drawRoundRect(sq, r, r, rim);
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** Material 3: a tonal circle (the brand colour pulled toward the dark surface) with a light tonal glyph. */
    static Drawable tonal(Context c, Brand b) {
        int S = 192;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG); bg.setColor(container(b.color));
        cv.drawCircle(S / 2f, S / 2f, S / 2f - 2, bg);
        glyph(c, cv, b.glyph, onContainer(b.color), S / 2f, S / 2f, S * 0.42f);
        return new BitmapDrawable(c.getResources(), bm);
    }

    static int container(int brand) { return Tile.blend(brand, 0xFF2B211E, 0.62f); }
    static int onContainer(int brand) { return Tile.blend(brand, 0xFFFFFFFF, 0.72f); }

    /** Classic 2013: a glossy tile in the vivid brand colour with a white glyph (the label sits under the tile). */
    static Drawable glossy(Context c, Brand b) {
        int W = 320, H = 180;
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        float[] hsv = new float[3]; Color.colorToHSV(b.color, hsv); hsv[2] = Math.max(hsv[2], 0.45f);
        int vivid = Color.HSVToColor(hsv);
        Paint bg = new Paint(); bg.setShader(new LinearGradient(0, 0, 0, H, Tile.blend(vivid, 0xFFFFFFFF, 0.28f), Tile.blend(vivid, 0xFF000000, 0.28f), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, H, bg);
        Paint gloss = new Paint(); gloss.setShader(new LinearGradient(0, 0, 0, H * 0.46f, 0x40FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, H * 0.46f, gloss);
        glyph(c, cv, b.glyph, b.ink == 0xFFE50914 ? 0xFFFFFFFF : b.ink, W / 2f, H / 2f + 4, H * 0.40f);
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** Clean: a thin line glyph and the name on a dark tile (paper white in the Light variation). */
    static Drawable line(Context c, Brand b, String label, boolean light) {
        int W = 320, H = 180;
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        cv.drawColor(light ? 0xFFFFFFFF : 0xFF17181B);
        glyph(c, cv, b.glyph, light ? 0xFF1C1C1F : 0xFFF5F5F7, W / 2f, H * 0.42f, H * 0.27f);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(light ? 0xFF6B6E75 : 0xFF8C8F96); tp.setTypeface(Ui.font(c, 500)); tp.setTextSize(21); tp.setTextAlign(Paint.Align.CENTER);
        cv.drawText(label.length() > 22 ? label.substring(0, 21) + "…" : label, W / 2f, H * 0.82f, tp); // the name sits inside the tile, as in the draft
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** tvOS: a wide banner in the brand colour with the glyph and the name side by side. */
    static Drawable wide(Context c, Brand b, String label) {
        int W = 320, H = 180;
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        int bg = b.color, ink = b.ink;
        if (b.glyph == R.drawable.ic_play && b.color == 0xFFE62117) { bg = 0xFFFFFFFF; ink = 0xFFE62117; } // YouTube: red on white
        if (b.color == 0xFF1DB954) { bg = 0xFF121212; ink = 0xFF1DB954; } // Spotify: green on black
        cv.drawColor(bg);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(ink); tp.setTypeface(Ui.font(c, 700)); tp.setTextSize(34);
        String l = label.length() > 14 ? label.substring(0, 13) + "…" : label;
        float g = 40, gap = 12, tw = tp.measureText(l), x = (W - g - gap - tw) / 2f;
        glyph(c, cv, b.glyph, ink, x + g / 2f, H / 2f, g);
        Paint.FontMetrics fm = tp.getFontMetrics();
        cv.drawText(l, x + g + gap, H / 2f - (fm.ascent + fm.descent) / 2f, tp);
        return new BitmapDrawable(c.getResources(), bm);
    }

    private static void glyph(Context c, Canvas cv, int res, int tint, float cx, float cy, float size) {
        Drawable d = c.getDrawable(res);
        if (d == null) return;
        d = d.mutate(); d.setTint(tint);
        d.setBounds(Math.round(cx - size / 2), Math.round(cy - size / 2), Math.round(cx + size / 2), Math.round(cy + size / 2));
        d.draw(cv);
    }
}
