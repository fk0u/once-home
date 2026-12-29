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
import tech.kousozo.tahoetv.core.AppPack;
import tv.clean.home.theme.Variant;

/** App pictures redrawn in each look's own icon language (the Figma theme drafts): wide colour banners with a glyph
 *  and the name (tvOS, only for apps without a TV banner of their own: the real banner comes first), real icons in Material 3 Expressive shapes (Material Flow), glossy tiles (Classic), squircles (Ringkas, Mac) and line glyphs
 *  on dark squares (Clean). Known apps get their colours and mark from the pack ([AppPack]); the rest keep their own icon in
 *  the look's shape. Settings → Display can put the pack on every app, or go back to the apps' own banners ([Pack]). */
final class ThemeArt {
    private ThemeArt() {}

    /** A known app: its brand colour, the glyph that stands for it, and the glyph's colour on that brand colour. */
    static final class Brand {
        final int color, glyph, ink; final AppPack.Art art; // [art]: an app of the pack, drawn with its own mark
        Brand(int color, int glyph, int ink) { this.color = color; this.glyph = glyph; this.ink = ink; art = null; }
        Brand(AppPack.Art art) { this.art = art; color = AppPack.mix(art.a, art.b, 0.3); glyph = 0; ink = art.ink; }
        boolean is(String id) { return art != null && art.id.equals(id); }
    }

    static boolean on(Context c) { return !"own".equals(Cfg.p(c).getString("app_art", "theme")) && !TvViewer.simpleMode(c); }

    static Brand brand(Home.App a) {
        if (a == null) return null;
        String p = a.pkg == null ? "" : a.pkg.toLowerCase(Locale.ROOT), l = a.label == null ? "" : a.label.toLowerCase(Locale.ROOT);
        if (LiveTv.PKG.equals(a.pkg)) return new Brand(0xFF8A5A3B, R.drawable.ic_tv, 0xFFFFFFFF);
        if (HomeDock.cast(a)) return new Brand(0xFF0F766E, R.drawable.ic_screen_share, 0xFFFFFFFF);
        if (a.port) return new Brand(0xFF475569, R.drawable.clean_ic_input, 0xFFFFFFFF); // before the names: a port can be called "PlayStation" or "Chromecast"
        AppPack.Art art = a.builtin ? null : AppPack.find(a.pkg, a.label);
        if (art != null) return new Brand(art);
        if (l.contains("karkade")) return new Brand(0xFF4FA9E8, R.drawable.ic_smile, 0xFFFFFFFF);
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
        String style = Pack.style(h, a.pkg);
        if (style != null) { a.real = Pack.banner(h, a, HomeDock.ownIcon(h, pm, a), style); b = null; }
        if (TvViewer.simpleMode(h)) { if (style != null) { a.banner = a.real; a.icon = false; a.color = Ui.average(a.banner); } return; } // Simple mode keeps its plain tiles
        if ("material".equals(look) && !TvViewer.simpleMode(h)) { // Material Flow (Pixel): every app's real icon in a Material 3 Expressive shape
            a.banner = Flow.icon(h, HomeDock.rawIcon(h, pm, a), a.pkg == null ? 0 : a.pkg.hashCode()); a.icon = true;
            a.color = Ui.average(a.banner);
            return;
        }
        if (("tvos".equals(look) || "minimal".equals(look) || "nothing".equals(look)) && !icons && !TvViewer.simpleMode(h)) { // tvOS Default and Clean: an app's own TV banner, else one in its own colours
            if (a.real != null && (style != null || !a.builtin)) a.banner = a.real;
            else if (!"own".equals(Pack.choice(h, a.pkg))) a.banner = drawn(h, a, HomeDock.ownIcon(h, pm, a), 1f);
            a.icon = false; a.color = Ui.average(a.banner);
            return;
        }
        if (style != null && !icons) { a.banner = a.real; a.icon = false; a.color = Ui.average(a.banner); return; } // Classic
        if (b == null) { if (icons) HomeDock.iconize(h, pm, a, "compact".equals(look) ? 0.30f : 0.225f); return; } // Mac and Ringkas show every app as an icon (their look), in their own corner radius
        switch (look) {
            case "mac": a.banner = squircle(h, b, 0.225f); a.icon = true; break;
            case "compact": a.banner = squircle(h, b, 0.30f); a.icon = true; break;
            case "classic": a.banner = glossy(h, b); a.icon = false; break;
            default: return;
        }
        a.color = b.color;
    }

    /** The banner of an app that has none of its own: the pack's for the apps it knows, else one in its icon's colour. */
    static Drawable drawn(Context c, Home.App a, Drawable icon, float scale) {
        boolean ours = a.builtin || a.port || LiveTv.PKG.equals(a.pkg);
        return !ours && AppPack.find(a.pkg, a.label) != null ? Pack.banner(c, a, icon, "color", scale) : Identity.banner(c, a, icon);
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
        glyph(c, cv, b, b.ink, S / 2f, S / 2f, S * 0.40f);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(2); rim.setColor(0x33FFFFFF);
        cv.drawRoundRect(sq, r, r, rim);
        return new BitmapDrawable(c.getResources(), bm);
    }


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
        glyph(c, cv, b, 0xFFFFFFFF, W / 2f, H / 2f + 4, H * 0.40f);
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** Classic's 2013 channel tile, drawn for ONCE (no third-party artwork): the service's colours and a wordmark or
     *  glyph, big and centred, the way the 2013 set-top box showed its channels. The gloss is laid over it by FirstHome. */
    static Drawable atv(Context c, Brand b, String label) {
        int W = 600, H = 340;
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        int top, bottom, ink = 0xFFFFFFFF; String word = null; int wordInk = 0xFFFFFFFF; boolean glyphToo = true;
        if (b.is("youtube")) { top = 0xFFFFFFFF; bottom = 0xFFD9D9DC; ink = 0xFFE62117; word = label; wordInk = 0xFF282828; } // YouTube: white tile, red play, dark name
        else if (b.is("netflix")) { top = 0xFF2A2A2A; bottom = 0xFF050505; word = label.toUpperCase(Locale.ROOT); wordInk = 0xFFE50914; glyphToo = false; } // Netflix: a red wordmark on black
        else if (b.is("spotify")) { top = 0xFF2B2B2B; bottom = 0xFF0C0C0C; ink = 0xFF1ED760; word = label; } // Spotify: green on near-black
        else { float[] hsv = new float[3]; Color.colorToHSV(b.color, hsv); hsv[1] = Math.min(1f, hsv[1] * 1.1f); hsv[2] = Math.max(hsv[2], 0.62f);
            int v = Color.HSVToColor(hsv); top = Tile.blend(v, 0xFFFFFFFF, 0.30f); bottom = Tile.blend(v, 0xFF000000, 0.30f); ink = 0xFFFFFFFF; word = label; glyphToo = b.art == null || b.art.mark == null; } // the 2013 tiles were wordmarks: glyph and name
        Paint bg = new Paint(); bg.setShader(new LinearGradient(0, 0, 0, H, top, bottom, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, H, bg);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setTypeface(Ui.font(c, 800)); tp.setColor(wordInk);
        tp.setShadowLayer(4, 0, 2, wordInk == 0xFFFFFFFF ? 0x66000000 : 0x00000000);
        if (word != null) {
            String w = word.length() > 14 ? word.substring(0, 13) + "…" : word;
            float g = glyphToo ? 96 : 0, gap = glyphToo ? 22 : 0;
            tp.setTextSize(glyphToo ? 78 : 104);
            while (g + gap + tp.measureText(w) > W * 0.86f) tp.setTextSize(tp.getTextSize() - 2);
            float tw = tp.measureText(w), x = (W - g - gap - tw) / 2f;
            if (glyphToo) glyph(c, cv, b, ink, x + g / 2f, H / 2f, g);
            Paint.FontMetrics fm = tp.getFontMetrics();
            cv.drawText(w, x + g + gap, H / 2f - (fm.ascent + fm.descent) / 2f, tp);
        } else {
            glyph(c, cv, b, 0x55000000, W / 2f, H / 2f + 5, H * 0.50f);
            glyph(c, cv, b, ink, W / 2f, H / 2f, H * 0.50f);
        }
        return new BitmapDrawable(c.getResources(), bm);
    }

    private static void glyph(Context c, Canvas cv, Brand b, int tint, float cx, float cy, float size) {
        Drawable d = b.art != null ? new Pack.Mark(c, b.art, tint) : c.getDrawable(b.glyph);
        if (d == null) return;
        if (b.art == null) { d = d.mutate(); d.setTint(tint); }
        d.setBounds(Math.round(cx - size / 2), Math.round(cy - size / 2), Math.round(cx + size / 2), Math.round(cy + size / 2));
        d.draw(cv);
    }
}
