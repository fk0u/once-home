package tv.clean.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import java.util.HashMap;
import java.util.Map;

/** Every app and channel in its own colours. An app without a TV banner gets one drawn from its icon: its colour, its
 *  mark large behind the name. ONCE's own three (Live, Music, Karkade) have a motif each: broadcast rings, an
 *  equaliser and game-pad shapes. Channels take the colour of their logo. */
final class Identity {
    private Identity() {}

    static final int W = 400, H = 225; // 16:9, the shape of a TV banner

    // ------------------------------------------------------------------ colours

    /** The colour a picture is known by: its strongest hue, or 0 when it has none (black, white, grey). */
    static int vivid(Drawable d) {
        if (d == null) return 0;
        Bitmap bm = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        Rect old = d.copyBounds();
        d.setBounds(0, 0, 32, 32); d.draw(new Canvas(bm)); d.setBounds(old);
        int c = vivid(bm); bm.recycle();
        return c;
    }

    static int vivid(Bitmap src) {
        Bitmap bm = src.getWidth() == 32 && src.getHeight() == 32 ? src : Bitmap.createScaledBitmap(src, 32, 32, true);
        int[] px = new int[32 * 32]; bm.getPixels(px, 0, 32, 0, 0, 32, 32);
        if (bm != src) bm.recycle();
        float[] weight = new float[12], r = new float[12], g = new float[12], b = new float[12], hsv = new float[3];
        for (int p : px) {
            if (Color.alpha(p) < 128) continue;
            Color.colorToHSV(p, hsv);
            float s = hsv[1] * hsv[2];
            if (s < 0.18f) continue;
            int k = Math.min(11, (int) (hsv[0] / 30f));
            weight[k] += s; r[k] += s * Color.red(p); g[k] += s * Color.green(p); b[k] += s * Color.blue(p);
        }
        int best = 0; for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
        if (weight[best] < 12f) return 0; // about 2% of the picture: a speck is not its colour
        return Color.rgb((int) (r[best] / weight[best]), (int) (g[best] / weight[best]), (int) (b[best] / weight[best]));
    }

    /** [c] with its lightness set to [v] and its saturation kept inside a range that looks good on a TV. */
    static int tone(int c, float v) {
        float[] hsv = new float[3]; Color.colorToHSV(c, hsv);
        hsv[1] = hsv[1] < 0.08f ? hsv[1] : Math.max(0.45f, Math.min(hsv[1], 0.85f)); hsv[2] = v;
        return Color.HSVToColor(hsv);
    }

    private static int turn(int c, float deg) {
        float[] hsv = new float[3]; Color.colorToHSV(c, hsv); hsv[0] = (hsv[0] + deg + 360) % 360;
        return Color.HSVToColor(hsv);
    }

    private static final int[] SOFT = {0xFF7C45D6, 0xFFD6437F, 0xFF3F6FE0, 0xFF2F9E6E, 0xFFE07B3C, 0xFF2C9CB8};
    private static final Map<String, Integer> CHANNEL = new HashMap<>();

    /** Two tones for a title without a poster: always the same ones for the same name. */
    static int[] pair(String name) { int c = own(name); return new int[]{tone(c, 0.70f), tone(c, 0.32f)}; }

    private static int own(String name) { return SOFT[Math.abs((name == null ? 0 : name.hashCode()) % SOFT.length)]; }

    /** A channel's colour, from its logo once that is loaded; until then (or for a black-and-white logo) a steady one of its own. */
    static int channel(String name, String logo) {
        Integer known = logo == null ? null : CHANNEL.get(logo);
        if (known != null) return known;
        Bitmap bm = logo == null ? null : Logos.cached(logo);
        int own = own(name);
        if (bm == null) return own;
        int c = vivid(bm); if (c == 0) c = own;
        if (CHANNEL.size() > 300) CHANNEL.clear();
        CHANNEL.put(logo, c);
        return c;
    }

    /** Calls [paint] with the channel's colour now, and again when its logo has arrived with a better one. */
    static void tint(tech.kousozo.tahoetv.core.LocalTv.Entry e, Cb<Integer> paint) {
        String logo = e.getChannel().getLogo(); int first = channel(e.getName(), logo);
        paint.accept(first);
        if (logo != null && Logos.cached(logo) == null) Logos.fetchAsync(logo, b -> { int c = channel(e.getName(), logo); if (c != first) paint.accept(c); });
    }

    // ------------------------------------------------------------------ banners

    /** The banner of an app that has none of its own. [icon] is its launcher icon. */
    static Drawable banner(Context c, Home.App a, Drawable icon) {
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        if (LiveTv.PKG.equals(a.pkg)) { ground(cv, 0xFFF28A3C, 0xFF7A1F3D); rings(cv); }
        else if (karkade(a)) { ground(cv, KARKADE[0], KARKADE[1]); pads(cv); icon = glyph(c, R.drawable.ic_gamepad_2); }
        else if (a.builtin) { ground(cv, MUSIC[0], MUSIC[1]); bars(cv); icon = glyph(c, R.drawable.ic_music); }
        else if (HomeDock.cast(a)) { ground(cv, CAST[0], CAST[1]); rings(cv); icon = glyph(c, R.drawable.ic_screen_share); }
        else if (a.port) { ground(cv, PORT[0], PORT[1]); icon = glyph(c, R.drawable.clean_ic_input); }
        else {
            ThemeArt.Brand b = ThemeArt.brand(a);
            int v = icon == null ? 0 : vivid(icon);
            int base = v != 0 ? v : b != null ? b.color : 0xFF5B6478;
            ground(cv, tone(base, 0.72f), tone(turn(base, -18), 0.30f));
            if (icon != null) mark(cv, icon, 46);
        }
        Rect keep = icon == null ? null : icon.copyBounds();
        float x = 34;
        if (icon != null) {
            int s = 92, top = (H - s) / 2;
            boolean flat = a.builtin || a.port; // our glyphs are plain white: no plate
            if (flat) { int in = 12; icon.setBounds((int) x + in - 8, top + in, (int) x + s - in - 8, top + s - in); icon.draw(cv); x += s - 4; }
            else {
                cv.save(); Path clip = new Path(); clip.addRoundRect(new RectF(x, top, x + s, top + s), 24, 24, Path.Direction.CW); cv.clipPath(clip);
                icon.setBounds((int) x, top, (int) x + s, top + s); icon.draw(cv); cv.restore(); x += s + 20;
            }
            icon.setBounds(keep);
        }
        name(c, cv, a.label == null ? "" : a.label, x, W - 24 - x, 0xFFFFFFFF, true);
        return new BitmapDrawable(c.getResources(), bm);
    }

    private static final int[] KARKADE = {0xFF23B7E5, 0xFF4338CA}, MUSIC = {0xFFFF5470, 0xFF6D28D9}, PORT = {0xFF64748B, 0xFF1E293B}, CAST = {0xFF14B8A6, 0xFF1D4ED8};

    static boolean karkade(Home.App a) { return a.builtin && (a.module == AppInstaller.KARKADE || java.util.Arrays.asList(AppInstaller.KARKADE.pkgs).contains(a.pkg)); }

    /** The icon of Karkade or Music while it is not installed: its banner's colours with the glyph. */
    static Drawable icon(Context c, boolean karkade) { return karkade ? icon(c, KARKADE, R.drawable.ic_gamepad_2) : icon(c, MUSIC, R.drawable.ic_music); }

    /** The icon of one of the TV's own HDMI or AV ports. */
    static Drawable castIcon(Context c) { return icon(c, CAST, R.drawable.ic_screen_share); }
    static Drawable portIcon(Context c) { return icon(c, PORT, R.drawable.clean_ic_input); }

    private static Drawable icon(Context c, int[] k, int glyph) {
        if (android.os.Build.VERSION.SDK_INT >= 26) return new android.graphics.drawable.AdaptiveIconDrawable( // fills any shape a look cuts it to
                new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, k),
                new android.graphics.drawable.InsetDrawable(glyph(c, glyph), 0.33f));
        int s = 192; Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setShader(new LinearGradient(0, 0, s, s, k[0], k[1], Shader.TileMode.CLAMP));
        cv.drawRoundRect(0, 0, s, s, 42, 42, p);
        Drawable g = glyph(c, glyph); g.setBounds(44, 44, s - 44, s - 44); g.draw(cv);
        return new BitmapDrawable(c.getResources(), bm);
    }

    /** The name in one line, or two when it is long, as large as fits. */
    static void name(Context c, Canvas cv, String label, float x, float max, int ink, boolean shadow) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG); t.setColor(ink); t.setTypeface(Ui.font(c, 800)); if (shadow && ink == 0xFFFFFFFF) t.setShadowLayer(6, 0, 2, 0x59000000);
        String one = label.trim(), two = "";
        t.setTextSize(48);
        int cut = one.lastIndexOf(' ', Math.max(1, one.length() / 2 + 2)); if (cut <= 0) cut = one.indexOf(' ');
        if (t.measureText(one) > max * 1.25f && cut > 0) { two = one.substring(cut + 1); one = one.substring(0, cut); }
        float size = 48; while (size > 26 && Math.max(t.measureText(one), t.measureText(two)) > max) { size -= 2; t.setTextSize(size); }
        one = android.text.TextUtils.ellipsize(one, t, max, android.text.TextUtils.TruncateAt.END).toString();
        two = android.text.TextUtils.ellipsize(two, t, max, android.text.TextUtils.TruncateAt.END).toString();
        Paint.FontMetrics m = t.getFontMetrics(); float line = (m.descent - m.ascent) * 0.92f, mid = H / 2f - (m.ascent + m.descent) / 2f;
        if (two.isEmpty()) cv.drawText(one, x, mid, t);
        else { cv.drawText(one, x, mid - line / 2, t); cv.drawText(two, x, mid + line / 2, t); }
    }

    private static Drawable glyph(Context c, int res) { Drawable d = c.getDrawable(res).mutate(); d.setTint(0xFFFFFFFF); return d; }

    private static void ground(Canvas cv, int a, int b) {
        Paint p = new Paint(); p.setShader(new LinearGradient(0, 0, W, H, a, b, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, H, p);
    }

    /** The app's own icon, very large and faint, running off the right edge. */
    static void mark(Canvas cv, Drawable icon, int alpha) {
        Rect keep = icon.copyBounds();
        int s = 300; float cx = W * 0.90f, cy = H * 0.56f;
        cv.saveLayerAlpha(0, 0, W, H, alpha);
        cv.rotate(-12, cx, cy);
        Path clip = new Path(); clip.addRoundRect(new RectF(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f), 70, 70, Path.Direction.CW); cv.clipPath(clip);
        icon.setBounds((int) (cx - s / 2f), (int) (cy - s / 2f), (int) (cx + s / 2f), (int) (cy + s / 2f)); icon.draw(cv);
        cv.restore();
        icon.setBounds(keep);
    }

    /** ONCE Live and ONCE Cast: a signal at the corner. */
    private static void rings(Canvas cv) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(20);
        for (int i = 0; i < 5; i++) { p.setColor((0x3A - i * 8) << 24 | 0xFFFFFF); cv.drawCircle(W - 18, H - 6, 44 + i * 46, p); }
        p.setStyle(Paint.Style.FILL); p.setColor(0x66FFFFFF); cv.drawCircle(W - 18, H - 6, 18, p);
    }

    /** Music: an equaliser along the bottom. */
    private static void bars(Canvas cv) {
        float[] k = {0.26f, 0.42f, 0.30f, 0.58f, 0.40f, 0.72f, 0.50f, 0.86f, 0.62f, 0.94f, 0.70f, 0.54f};
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float w = W / (float) k.length;
        for (int i = 0; i < k.length; i++) {
            p.setColor((0x12 + i * 3) << 24 | 0xFFFFFF);
            cv.drawRoundRect(i * w + 5, H - H * k[i], (i + 1) * w - 5, H + 20, 12, 12, p);
        }
    }

    /** Karkade: the four shapes of a game pad's buttons. */
    private static void pads(Canvas cv) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(13); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0x38FFFFFF);
        cv.drawCircle(W - 44, 112, 27, p);
        cv.drawRoundRect(W - 172, 88, W - 124, 136, 8, 8, p);
        Path t = new Path(); t.moveTo(W - 96, 14); t.lineTo(W - 66, 62); t.lineTo(W - 126, 62); t.close(); cv.drawPath(t, p);
        cv.drawLine(W - 118, 164, W - 74, 208, p); cv.drawLine(W - 74, 164, W - 118, 208, p);
    }
}
