package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.AppPack;
import tech.kousozo.tahoetv.core.SvgPath;

/** Draws the icon and banner pack ([AppPack] in core) on this TV and keeps the choice of who wears it: pref "app_art" for
 *  the whole TV ("theme", one of the pack's styles, or "own"), "app_art_each" for single apps. An app outside the pack gets
 *  the same tile in its icon's colour, with that icon as its mark. */
final class Pack {
    private Pack() {}

    private static final int W = Identity.W, H = Identity.H;

    // ------------------------------------------------------------------ who wears what

    private static String eachOf; private static Map<String, String> each = new HashMap<>();

    private static synchronized Map<String, String> each(Context c) {
        String s = Cfg.p(c).getString("app_art_each", "");
        if (s.equals(eachOf)) return each;
        Map<String, String> m = new HashMap<>();
        if (!s.isEmpty()) try { JSONObject j = new JSONObject(s); for (java.util.Iterator<String> it = j.keys(); it.hasNext(); ) { String k = it.next(); m.put(k, j.optString(k)); } } catch (org.json.JSONException ignored) { }
        eachOf = s; each = m;
        return m;
    }

    /** The TV's choice, or this app's own: "theme", "color", "dark", "light" or "own". */
    static String choice(Context c, String pkg) { String mine = pkg == null ? null : each(c).get(pkg); return mine != null ? mine : Cfg.p(c).getString("app_art", "theme"); }

    /** This app's own choice, null when it follows the TV. */
    static String mine(Context c, String pkg) { return each(c).get(pkg); }

    /** The pack style this app wears, null when it doesn't. */
    static String style(Context c, String pkg) { String s = choice(c, pkg); return AppPack.STYLES.contains(s) ? s : null; }

    /** Changes with every choice: part of the key of anything that keeps drawn apps. */
    static String sig(Context c) { SharedPreferences p = Cfg.p(c); return p.getString("app_art", "theme") + p.getString("app_art_each", ""); }

    /** [pkg] null: for the whole TV. [value] null: the app follows the TV again. */
    static void choose(Context c, String pkg, String value) {
        SharedPreferences.Editor e = Cfg.p(c).edit();
        if (pkg == null) e.putString("app_art", value);
        else {
            Map<String, String> m = new HashMap<>(each(c));
            if (value == null) m.remove(pkg); else m.put(pkg, value);
            e.putString("app_art_each", m.isEmpty() ? "" : new JSONObject(m).toString());
        }
        e.commit();
    }

    // ------------------------------------------------------------------ the marks

    private static final Map<String, Path> PATHS = new HashMap<>();

    private static synchronized Path path(AppPack.Art art) {
        Path p = PATHS.get(art.id);
        if (p != null) return p;
        Path out = shape(art.path);
        PATHS.put(art.id, out);
        return out;
    }

    /** An SVG path in a 24 x 24 box, as Android draws it. */
    static Path shape(String d) {
        final Path out = new Path(); out.setFillType(Path.FillType.EVEN_ODD);
        SvgPath.walk(d, new SvgPath.Sink() {
            @Override public void move(float x, float y) { out.moveTo(x, y); }
            @Override public void line(float x, float y) { out.lineTo(x, y); }
            @Override public void cubic(float x1, float y1, float x2, float y2, float x, float y) { out.cubicTo(x1, y1, x2, y2, x, y); }
            @Override public void close() { out.close(); }
        });
        return out;
    }

    /** An app's mark in one colour: its shape, or its letters fitted to the box. */
    static final class Mark extends Drawable {
        private final Path path; private final String text; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Mark(Context c, AppPack.Art art, int ink) {
            path = art.path == null ? null : path(art); text = art.mark; p.setColor(ink);
            if (text != null) { p.setTypeface(heavy(c)); p.setTextAlign(Paint.Align.CENTER); }
        }

        @Override public void draw(Canvas cv) {
            Rect b = getBounds(); float s = Math.min(b.width(), b.height());
            cv.save(); cv.translate(b.exactCenterX(), b.exactCenterY());
            if (path != null) { cv.scale(s / 24f, s / 24f); cv.translate(-12, -12); cv.drawPath(path, p); }
            else { p.setTextSize(100); float w = p.measureText(text); p.setTextSize(Math.min(s * 0.80f, 100 * s * 1.08f / w)); Paint.FontMetrics m = p.getFontMetrics(); Rect r = new Rect(); p.getTextBounds(text, 0, text.length(), r); cv.drawText(text, 0, -r.exactCenterY(), p); }
            cv.restore();
        }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Whether ONCE draws this app's mark itself, so it can stand in one colour. */
    static boolean known(Context c, Home.App a) { return a.builtin || a.port || LiveTv.PKG.equals(a.pkg) || AppPack.find(a.pkg, a.label) != null; }

    /** That mark alone, in [ink]. */
    static Drawable mark(Context c, Home.App a, int ink) {
        AppPack.Art art = a.builtin || a.port || LiveTv.PKG.equals(a.pkg) ? null : AppPack.find(a.pkg, a.label);
        return art != null ? new Mark(c, art, ink) : tinted(c, glyph(a), ink);
    }

    /** The picture of ONCE's own pages and of a port, 0 for any other app. */
    private static int glyph(Home.App a) { return LiveTv.PKG.equals(a.pkg) ? R.drawable.ic_launcher_mono : HomeDock.cast(a) ? R.drawable.ic_screen_share : a.port ? R.drawable.clean_ic_input : !a.builtin ? 0 : Identity.karkade(a) ? R.drawable.ic_gamepad_2 : R.drawable.ic_music; }

    private static Typeface heavy(Context c) { return Ui.font(c, 800); }

    /** What one tile is made of. */
    private static final class Look { AppPack.Paint paint; Drawable mark, big; boolean own, word; String label; }

    private static Look look(Context c, Home.App a, Drawable icon, String style) {
        Look k = new Look(); k.label = a.label == null ? "" : a.label.trim();
        AppPack.Art art = a.builtin || a.port || LiveTv.PKG.equals(a.pkg) ? null : AppPack.find(a.pkg, a.label);
        if (art != null) {
            k.paint = AppPack.paint(art, style); k.mark = new Mark(c, art, k.paint.ink); k.big = new Mark(c, art, k.paint.ink); k.word = art.mark != null;
            if (k.label.length() > 18) k.label = art.name; // a store title, not a name
            return k;
        }
        int glyph = glyph(a);
        int hue = LiveTv.PKG.equals(a.pkg) ? 0xFFF28A3C : HomeDock.cast(a) ? 0xFF14B8A6 : a.port ? 0xFF8FA3BF : a.builtin ? Identity.karkade(a) ? 0xFF35A8EE : 0xFFFF5470 : icon == null ? 0 : Identity.vivid(icon);
        k.paint = AppPack.paint(hue == 0 ? 0xFF7C8596 : hue | 0xFF000000, style);
        if (glyph != 0) { k.mark = tinted(c, glyph, k.paint.ink); k.big = tinted(c, glyph, k.paint.ink); if (glyph == R.drawable.ic_launcher_mono) { k.mark = new InsetDrawable(k.mark, 0, 0, 0, 0) { @Override public void setBounds(int l, int t, int r, int b) { int o = (r - l) / 3; super.setBounds(l - o, t - o, r + o, b + o); } }; k.big = null; } }
        else { k.mark = icon; k.own = true; }
        return k;
    }

    private static Drawable tinted(Context c, int res, int ink) { Drawable d = c.getDrawable(res).mutate(); d.setTint(ink); return d; }

    // ------------------------------------------------------------------ banner and icon

    /** A 16:9 tile for [a] in one of the pack's styles. [icon] is its launcher icon, [scale] 1 for 400 x 225. */
    static Drawable banner(Context c, Home.App a, Drawable icon, String style, float scale) {
        if ("color".equals(style) && (a.builtin || a.port || LiveTv.PKG.equals(a.pkg))) return Identity.banner(c, a, icon); // ONCE's own already have theirs
        Look k = look(c, a, icon, style);
        Bitmap bm = Bitmap.createBitmap(Math.round(W * scale), Math.round(H * scale), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm); cv.scale(bm.getWidth() / (float) W, bm.getHeight() / (float) H);
        Paint bg = new Paint(Paint.DITHER_FLAG); bg.setShader(new LinearGradient(0, 0, W, H, k.paint.a, k.paint.b, Shader.TileMode.CLAMP)); cv.drawRect(0, 0, W, H, bg);
        boolean light = "light".equals(style);
        if (k.big != null) { // the mark once more, very large and faint, running off the corner
            int s = k.word ? 330 : 250, x = W - (k.word ? 60 : 72), y = Math.round(H * 0.72f);
            cv.saveLayerAlpha(0, 0, W, H, light ? 26 : 32); cv.rotate(-10, x, y); k.big.setBounds(x - s / 2, y - s / 2, x + s / 2, y + s / 2); k.big.draw(cv); cv.restore();
        } else if (k.own && k.mark != null) Identity.mark(cv, k.mark, light ? 30 : 46);
        if (k.word) { // a name that is its own logo: the name, large
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setTypeface(heavy(c)); t.setColor(k.paint.ink); t.setTextAlign(Paint.Align.CENTER); t.setTextSize(100);
            t.setTextSize(Math.min(92, 100 * 316 / t.measureText(k.label))); Paint.FontMetrics m = t.getFontMetrics();
            cv.drawText(k.label, W / 2f, H / 2f - (m.ascent + m.descent) / 2f, t);
            return new BitmapDrawable(c.getResources(), bm);
        }
        float x = 32;
        if (k.mark != null) {
            int s = k.own ? 88 : 76, top = (H - s) / 2; Rect keep = k.mark.copyBounds();
            if (k.own) { cv.save(); Path clip = new Path(); clip.addRoundRect(new RectF(x, top, x + s, top + s), 22, 22, Path.Direction.CW); cv.clipPath(clip); }
            k.mark.setBounds((int) x, top, (int) x + s, top + s); k.mark.draw(cv);
            if (k.own) { cv.restore(); k.mark.setBounds(keep); }
            x += s + (k.own ? 18 : 22);
        }
        Identity.name(c, cv, k.label, x, W - 22 - x, k.paint.name, !light);
        return new BitmapDrawable(c.getResources(), bm);
    }

    static Drawable banner(Context c, Home.App a, Drawable icon, String style) { return banner(c, a, icon, style, Cfg.lite(c) ? 0.8f : 1f); }

    /** A square icon in the same style: it fills whatever shape a look cuts it to. */
    static Drawable icon(Context c, Home.App a, Drawable icon, String style) {
        Look k = look(c, a, icon, style);
        if (k.own && k.mark == null) return null;
        int[] ground = {k.paint.a, k.paint.b};
        if (android.os.Build.VERSION.SDK_INT >= 26)
            return new AdaptiveIconDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, ground), new InsetDrawable(k.mark, k.own ? 0.27f : k.word ? 0.29f : 0.315f)); // the layers are half as large again as the icon
        int s = 192, in = k.own ? 30 : k.word ? 34 : 42; Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.DITHER_FLAG); p.setShader(new LinearGradient(0, 0, s, s, ground[0], ground[1], Shader.TileMode.CLAMP)); cv.drawRect(0, 0, s, s, p);
        Rect keep = k.mark.copyBounds(); k.mark.setBounds(in, in, s - in, s - in); k.mark.draw(cv); k.mark.setBounds(keep);
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** The full-screen backdrop while the app is focused, for an app whose banner is drawn here: its colours, deep enough for
     *  white text, and its mark, large, on the right. Null for an app shown with its real banner (that is the backdrop then). */
    static Stage stage(Context c, Home.App a) {
        if (a == null || a.builtin || a.port || LiveTv.PKG.equals(a.pkg)) return null;
        String style = style(c, a.pkg);
        AppPack.Art art = style == null && (a.own != null || "own".equals(choice(c, a.pkg))) ? null : AppPack.find(a.pkg, a.label);
        return art == null ? null : new Stage(c, art, "dark".equals(style));
    }

    static final class Stage extends Drawable {
        private final Mark mark; private final int from, to;

        Stage(Context c, AppPack.Art art, boolean dark) {
            AppPack.Paint p = AppPack.paint(art, dark ? "dark" : "color"); mark = new Mark(c, art, p.ink);
            from = dark ? p.a : AppPack.mix(p.a, 0xFF05060A, 0.38); to = dark ? p.b : AppPack.mix(p.b, 0xFF05060A, 0.58);
        }

        @Override public void draw(Canvas cv) {
            Rect b = getBounds(); int w = b.width(), h = b.height();
            Paint bg = new Paint(Paint.DITHER_FLAG); bg.setShader(new android.graphics.RadialGradient(w * 0.72f, h * 0.36f, w * 0.72f, from, to, Shader.TileMode.CLAMP)); cv.drawRect(b, bg);
            int s = Math.round(h * 0.78f), x = Math.round(w * 0.755f), y = Math.round(h * 0.43f);
            cv.saveLayerAlpha(0, 0, w, h, 105); cv.rotate(-8, x, y); mark.setBounds(x - s / 2, y - s / 2, x + s / 2, y + s / 2); mark.draw(cv); cv.restore();
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** The app's banner as it would be with [value] ("theme", a pack style, "own"), whatever is chosen now: for the previews. */
    static Drawable preview(Home h, PackageManager pm, Home.App a, String value, float scale) {
        Drawable icon = HomeDock.ownIcon(h, pm, a);
        if (AppPack.STYLES.contains(value)) return banner(h, a, icon, value, scale);
        if (a.own != null && !a.builtin) return a.own;
        if ("own".equals(value) && !a.builtin && !a.port && !LiveTv.PKG.equals(a.pkg)) return Tile.iconBanner(h, icon, a.label == null ? "" : a.label);
        return ThemeArt.drawn(h, a, icon, scale);
    }

    /** The same for its square icon. */
    static Drawable previewIcon(Home h, PackageManager pm, Home.App a, String value) {
        Drawable icon = HomeDock.ownIcon(h, pm, a), d = AppPack.STYLES.contains(value) ? icon(h, a, icon, value) : icon != null ? icon : icon(h, a, null, "color");
        return d == null ? null : Tile.square(h, d);
    }
}
