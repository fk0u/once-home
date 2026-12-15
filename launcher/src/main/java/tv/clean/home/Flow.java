package tv.clean.home;

import android.content.Context;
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
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

/** Material Flow, the look that replaced Material: a deep plum surface with soft pink, violet and peach blobs,
 *  organic blob shapes for apps and cards, a lilac pill for what is selected. One palette and the shapes every
 *  Material Flow screen shares (Home, the apps screen, Settings, search). */
final class Flow {
    private Flow() {}

    static final int BG = 0xFF221627, BG2 = 0xFF160D1A, SURFACE = 0xFF33253B, SURFACE2 = 0xFF3F2F48, LINE = 0x24FFFFFF;
    static final int LILAC = 0xFFE4C6FF, ON_LILAC = 0xFF2A1445, PEACH = 0xFFF6B4A0, ON_PEACH = 0xFF4A2118;
    static final int PINK = 0xFFE47CB8, VIOLET = 0xFF7C45D6, PLUM = 0xFF4A2470, ORANGE = 0xFFF39E6C, LIVE = 0xFFD32F44; // LIVE: white text at 4.9:1
    static final int TEXT = 0xFFFFFFFF, TEXT2 = 0xCCF3E8F7;

    static boolean on(Context c) { return "material".equals(Cfg.p(c).getString("home_style", "tvos")) && !TvViewer.simpleMode(c); }

    // ------------------------------------------------------------------ app tones

    /** {fill, ink} for an app's blob: the draft's tones for the known apps, else a soft tone of its own colour. */
    static int[] tone(Home.App a, int i) {
        ThemeArt.Brand b = ThemeArt.brand(a);
        String p = a == null || a.pkg == null ? "" : a.pkg.toLowerCase(java.util.Locale.ROOT), l = a == null || a.label == null ? "" : a.label.toLowerCase(java.util.Locale.ROOT);
        if (a == null) return new int[]{0xFF5A4560, 0xFFFFFFFF};
        if (LiveTv.PKG.equals(a.pkg)) return new int[]{0xFF7E67C9, 0xFFFFFFFF};
        if (p.contains("youtube") || l.contains("youtube")) return new int[]{0xFFF2655C, 0xFFFFFFFF};
        if (p.contains("netflix")) return new int[]{0xFFF5D06C, 0xFF3A2A12};
        if (p.contains("spotify")) return new int[]{0xFF5FAE7E, 0xFFFFFFFF};
        if (p.contains("vidio")) return new int[]{0xFF8C5BEF, 0xFFFFFFFF};
        if (l.contains("karkade")) return new int[]{0xFFF6C45C, 0xFF3A2A12};
        if (p.contains("browser") || p.contains("chrome") || p.contains("firefox") || l.contains("browser")) return new int[]{0xFF5490F0, 0xFFFFFFFF};
        if (b != null) return new int[]{soft(b.color), 0xFFFFFFFF};
        int[] cycle = {0xFF7E67C9, 0xFFE47CB8, 0xFF5490F0, 0xFF5FAE7E, 0xFFF39E6C, 0xFF8C5BEF};
        int avg = a.banner == null ? 0 : Ui.average(a.banner);
        return new int[]{avg == 0 ? cycle[Math.abs(i) % cycle.length] : soft(avg | 0xFF000000), 0xFFFFFFFF};
    }

    /** A brand colour made soft: lifted toward white, never black or neon. */
    static int soft(int c) {
        float[] hsv = new float[3]; android.graphics.Color.colorToHSV(c, hsv);
        hsv[1] = Math.min(hsv[1], 0.62f); hsv[2] = Math.max(0.62f, Math.min(hsv[2], 0.9f));
        return android.graphics.Color.HSVToColor(hsv);
    }

    // ------------------------------------------------------------------ the blob

    /** A soft organic shape inside w x h: a rounded square whose edge wobbles a little, different for every seed. */
    static Path blob(float x0, float y0, float w, float h, int seed, float wobble) {
        java.util.Random r = new java.util.Random(seed * 7919L + 17);
        float p1 = r.nextFloat() * 6.28f, p2 = r.nextFloat() * 6.28f, p3 = r.nextFloat() * 6.28f;
        float a1 = wobble * (0.6f + 0.4f * r.nextFloat()), a2 = wobble * 0.55f * r.nextFloat(), a3 = wobble * 0.35f * r.nextFloat();
        int n = 96;
        float[] xs = new float[n], ys = new float[n];
        float cx = x0 + w / 2f, cy = y0 + h / 2f;
        for (int i = 0; i < n; i++) {
            double t = i * Math.PI * 2 / n;
            float c = (float) Math.cos(t), s = (float) Math.sin(t);
            float k = 1 - a1 + a1 * (float) Math.sin(2 * t + p1) * 0.5f + a2 * (float) Math.sin(3 * t + p2) * 0.5f + a3 * (float) Math.sin(5 * t + p3) * 0.5f;
            float ex = (float) Math.copySign(Math.pow(Math.abs(c), 0.62), c), ey = (float) Math.copySign(Math.pow(Math.abs(s), 0.62), s); // a squircle, so the shape fills its box
            xs[i] = cx + ex * k * w / 2f; ys[i] = cy + ey * k * h / 2f;
        }
        Path path = new Path();
        path.moveTo((xs[n - 1] + xs[0]) / 2f, (ys[n - 1] + ys[0]) / 2f);
        for (int i = 0; i < n; i++) { int j = (i + 1) % n; path.quadTo(xs[i], ys[i], (xs[i] + xs[j]) / 2f, (ys[i] + ys[j]) / 2f); }
        path.close();
        return path;
    }

    /** A blob in one colour (or a gradient), with an optional focus ring drawn just inside its edge. */
    static final class BlobDrawable extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int seed, c1, c2; private final float wobble, ringW;
        private Path path; private boolean focused;

        BlobDrawable(int c1, int c2, int seed, float wobble, float ringW) {
            this.c1 = c1; this.c2 = c2; this.seed = seed; this.wobble = wobble; this.ringW = ringW;
            ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(ringW); ring.setColor(LILAC);
        }

        void setRing(boolean on) { focused = on; invalidateSelf(); }

        @Override protected void onBoundsChange(Rect b) {
            float in = ringW / 2f + 1;
            path = blob(b.left + in, b.top + in, b.width() - 2 * in, b.height() - 2 * in, seed, wobble);
            if (c1 != c2) fill.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP)); else fill.setColor(c1);
        }

        @Override public void draw(Canvas c) {
            if (path == null) onBoundsChange(getBounds());
            c.drawPath(path, fill);
            if (focused) c.drawPath(path, ring);
        }

        @Override public void setAlpha(int a) { fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A picture cut to a blob (the hero's channel picture). */
    static final class BlobImage extends ImageView {
        private final int seed; private Path path;
        BlobImage(Context c, int seed) { super(c); this.seed = seed; setScaleType(ScaleType.CENTER_CROP); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); path = blob(0, 0, w, h, seed, 0.10f); }
        @Override protected void onDraw(Canvas c) { if (path == null) { super.onDraw(c); return; } c.save(); c.clipPath(path); super.onDraw(c); c.restore(); }
    }

    /** Children cut to a blob (the hero's channel picture). */
    static final class BlobFrame extends android.widget.FrameLayout {
        private final int seed; private Path path;
        BlobFrame(Context c, int seed) { super(c); this.seed = seed; setWillNotDraw(false); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); path = blob(0, 0, w, h, seed, 0.10f); }
        @Override public void draw(Canvas c) { if (path == null) { super.draw(c); return; } c.save(); c.clipPath(path); super.draw(c); c.restore(); } // the background too
    }

    /** The Material 3 Expressive shapes of Pixel's Android (circle, cookies, clover, sunny, squircle), picked per app. */
    static Path shape(int kind, float x0, float y0, float w, float h) {
        Path p = new Path();
        float cx = x0 + w / 2f, cy = y0 + h / 2f, r = Math.min(w, h) / 2f;
        int k = Math.abs(kind) % 6;
        if (k == 0) { p.addCircle(cx, cy, r, Path.Direction.CW); return p; }
        if (k == 5) { p.addRoundRect(x0, y0, x0 + w, y0 + h, r * 0.62f, r * 0.62f, Path.Direction.CW); return p; }
        int n = k == 1 ? 9 : k == 2 ? 4 : k == 3 ? 12 : 6; // cookie 9, clover 4, sunny 12, cookie 6
        float amp = k == 1 ? 0.06f : k == 2 ? 0.13f : k == 3 ? 0.035f : 0.07f;
        for (int i = 0; i <= 360; i += 2) {
            double t = Math.toRadians(i);
            float rr = r * (1 - amp + amp * (float) Math.cos(n * t));
            float x = cx + rr * (float) Math.cos(t), y = cy + rr * (float) Math.sin(t);
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /** An app's real icon in its Pixel shape: an adaptive icon fills the shape (its own background and foreground,
     *  as the Pixel launcher masks it); any other icon sits on a soft container tinted with its own colour. */
    static Drawable icon(Context ctx, Drawable own, int seed) {
        int S = 192;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Path shape = shape(seed, 6, 6, S - 12, S - 12);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.save(); c.clipPath(shape);
        Rect keep = own == null ? null : new Rect(own.getBounds()); // the icon may be shared: put its bounds back after
        if (android.os.Build.VERSION.SDK_INT >= 26 && own instanceof android.graphics.drawable.AdaptiveIconDrawable) { // API 26+: older Android has no adaptive icons
            android.graphics.drawable.AdaptiveIconDrawable ad = (android.graphics.drawable.AdaptiveIconDrawable) own;
            int over = Math.round(S * 0.25f); // adaptive layers are 108 units for a 72-unit visible area
            if (ad.getBackground() != null) { ad.getBackground().setBounds(-over, -over, S + over, S + over); ad.getBackground().draw(c); }
            if (ad.getForeground() != null) { ad.getForeground().setBounds(-over, -over, S + over, S + over); ad.getForeground().draw(c); }
        } else {
            int avg = own == null ? VIOLET : Ui.average(own) | 0xFF000000;
            p.setShader(new LinearGradient(0, 0, S, S, Tile.blend(soft(avg), 0xFFFFFFFF, 0.55f), Tile.blend(soft(avg), 0xFFFFFFFF, 0.30f), Shader.TileMode.CLAMP));
            c.drawRect(0, 0, S, S, p);
            if (own != null) { int gs = Math.round(S * 0.64f); own.setBounds((S - gs) / 2, (S - gs) / 2, (S + gs) / 2, (S + gs) / 2); own.draw(c); }
        }
        c.restore();
        if (own != null) { own.setBounds(keep);
            if (android.os.Build.VERSION.SDK_INT >= 26 && own instanceof android.graphics.drawable.AdaptiveIconDrawable) { android.graphics.drawable.AdaptiveIconDrawable ad = (android.graphics.drawable.AdaptiveIconDrawable) own; if (ad.getBackground() != null) ad.getBackground().setBounds(keep); if (ad.getForeground() != null) ad.getForeground().setBounds(keep); } }
        return new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bm);
    }

    /** A small coloured blob with a white glyph: the icons of Settings' sections. */
    static Drawable badge(Context ctx, int glyph, int i, int sizePx) {
        int[] cols = {0xFF8C5BEF, 0xFFE47CB8, 0xFFF39E6C, 0xFF5FAE7E, 0xFF5490F0, 0xFF7E67C9, 0xFFF2655C, 0xFF5A8FD8, 0xFFB07CFF};
        int c0 = cols[Math.abs(i) % cols.length];
        Bitmap bm = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, sizePx, sizePx, Tile.blend(c0, 0xFFFFFFFF, 0.15f), Tile.blend(c0, 0xFF000000, 0.12f), Shader.TileMode.CLAMP));
        c.drawPath(blob(2, sizePx * 0.08f, sizePx - 4, sizePx * 0.84f, i * 31 + 3, 0.14f), p);
        Drawable g = ctx.getDrawable(glyph).mutate(); g.setTint(0xFFFFFFFF);
        int gs = Math.round(sizePx * 0.42f); g.setBounds((sizePx - gs) / 2, (sizePx - gs) / 2, (sizePx + gs) / 2, (sizePx + gs) / 2); g.draw(c);
        android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bm);
        d.setBounds(0, 0, sizePx, sizePx);
        return d;
    }

    // ------------------------------------------------------------------ surfaces

    /** The Material Flow background: deep plum with soft gradient blobs at the edges. */
    static Bitmap wall(int w, int h) {
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); // opaque: half the memory, like the other drawn walls
        Canvas c = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, BG, BG2, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        edges(c, w, h, 1f);
        return bm;
    }

    /** The edge blobs on any canvas; [alpha] 0..1. */
    static void edges(Canvas c, float w, float h, float alpha) {
        for (float[] k : edgeSpec(w, h)) blobAt(c, k[0], k[1], k[2], k[3], (int) k[4], (int) k[5], (int) k[6], alpha * k[7]);
    }

    /** {x, y, w, h, seed, colour a, colour b, alpha} of the background's edge blobs. */
    static float[][] edgeSpec(float w, float h) {
        return new float[][]{
            {w * 0.56f, -h * 0.13f, w * 0.20f, h * 0.24f, 3, PINK, VIOLET, 1f},
            {-w * 0.05f, h * 0.20f, w * 0.08f, h * 0.20f, 5, PINK, VIOLET, 0.9f},
            {-w * 0.10f, h * 0.70f, w * 0.32f, h * 0.42f, 7, VIOLET, PINK, 1f},
            {w * 0.12f, h * 0.88f, w * 0.18f, h * 0.24f, 11, PINK, ORANGE, 0.9f},
            {w * 0.80f, h * 0.84f, w * 0.30f, h * 0.30f, 13, PINK, ORANGE, 1f},
            {w * 0.86f, -h * 0.08f, w * 0.18f, h * 0.20f, 17, VIOLET, PLUM, 0.8f}};
    }

    private static void blobAt(Canvas c, float x, float y, float w, float h, int seed, int a, int b, float alpha) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(x, y, x + w, y + h, a, b, Shader.TileMode.CLAMP));
        p.setAlpha(Math.round(255 * alpha * 0.85f));
        c.drawPath(blob(x, y, w, h, seed, 0.16f), p);
    }

    /** A drawable made of filled paths, built once per size (TV focus and scroll redraw often): optional clip
     *  path first, then each layer inside it. */
    abstract static class Layers extends Drawable {
        final java.util.List<Path> paths = new java.util.ArrayList<>();
        final java.util.List<Paint> paints = new java.util.ArrayList<>();
        Path clip; int firstClipped = Integer.MAX_VALUE;
        abstract void build(Rect b);
        void add(Path path, Paint paint) { paths.add(path); paints.add(paint); }
        static Paint grad(float x0, float y0, float x1, float y1, int a, int b) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setShader(new LinearGradient(x0, y0, x1, y1, a, b, Shader.TileMode.CLAMP)); return p; }
        static Paint solid(int color, int alpha) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setAlpha(alpha); return p; }
        @Override protected void onBoundsChange(Rect b) { paths.clear(); paints.clear(); clip = null; firstClipped = Integer.MAX_VALUE; if (!b.isEmpty()) build(b); }
        @Override public void draw(Canvas c) {
            for (int i = 0; i < paths.size(); i++) {
                if (i == firstClipped && clip != null) { c.save(); c.clipPath(clip); }
                c.drawPath(paths.get(i), paints.get(i));
            }
            if (clip != null && firstClipped < paths.size()) c.restore();
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A full-screen surface for sheets (Settings, search, all apps): the background, drawn at the view's size. */
    static Drawable sheet() {
        return new Layers() {
            @Override void build(Rect b) {
                Path all = new Path(); all.addRect(new RectF(b), Path.Direction.CW);
                add(all, grad(b.left, b.top, b.right, b.bottom, BG, BG2));
                float w = b.width(), h = b.height(), x = b.left, y = b.top;
                float[][] e = edgeSpec(w, h);
                for (float[] k : e) { Paint p = grad(x + k[0], y + k[1], x + k[0] + k[2], y + k[1] + k[3], (int) k[5], (int) k[6]); p.setAlpha(Math.round(255 * k[7] * 0.9f * 0.85f)); add(blob(x + k[0], y + k[1], k[2], k[3], (int) k[4], 0.16f), p); }
            }
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    /** The hero card: a wide plum-to-violet blob, with pink and peach blobs washing in from the right. */
    static Drawable hero(int seed) {
        return new Layers() {
            @Override void build(Rect b) {
                float w = b.width(), h = b.height(), l = b.left, t = b.top;
                Path base = blob(l, t, w, h, seed, 0.05f);
                add(base, grad(l, 0, b.right, 0, PLUM, VIOLET));
                clip = base; firstClipped = 1;
                add(blob(l + w * 0.52f, t - h * 0.05f, w * 0.55f, h, seed + 1, 0.14f), grad(l + w * 0.5f, t, b.right, b.bottom, 0xFF9B4FC9, PINK));
                add(blob(l + w * 0.76f, t + h * 0.38f, w * 0.30f, h * 0.75f, seed + 2, 0.14f), grad(l + w * 0.75f, t + h * 0.4f, b.right, b.bottom, PINK, ORANGE));
                add(blob(l + w * 0.40f, t + h * 0.70f, w * 0.40f, h * 0.55f, seed + 3, 0.14f), grad(l + w * 0.38f, b.bottom, l + w * 0.7f, t + h * 0.6f, 0xFFB45CC0, PINK));
            }
        };
    }

    /** "On now" cards: a two-tone gradient with soft waves along the bottom, in four palettes. */
    static Drawable waves(int i, float radius) {
        int[][] pal = {{0xFF9A86F0, 0xFF5B3FC6, 0xFFB7A6FF}, {0xFFF19AB8, 0xFFE0609A, 0xFFF6B08A}, {0xFF8CA4F6, 0xFF5577E6, 0xFF9CCBFF}, {0xFF8ACFA4, 0xFF5BAE84, 0xFFF3D46E}};
        int[] k = pal[Math.abs(i) % pal.length];
        return new Layers() {
            @Override void build(Rect b) {
                Path card = new Path(); card.addRoundRect(new RectF(b), radius, radius, Path.Direction.CW);
                add(card, grad(b.left, b.top, b.right, b.bottom, k[0], k[1]));
                clip = card; firstClipped = 1;
                add(wave(b, 0.55f, 0.16f, 1.2f, 0.2f), solid(k[1], 170));
                add(wave(b, 0.72f, 0.14f, 0.9f, 2.1f), solid(k[2], 220));
            }
        };
    }

    private static Path wave(Rect b, float at, float amp, float freq, float phase) {
        Path p = new Path(); float w = b.width(), h = b.height();
        p.moveTo(b.left, b.bottom);
        for (int i = 0; i <= 48; i++) {
            float x = b.left + w * i / 48f;
            float y = b.top + h * at - h * amp * (float) Math.sin(phase + freq * Math.PI * i / 48f);
            p.lineTo(x, y);
        }
        p.lineTo(b.right, b.bottom); p.close();
        return p;
    }

    /** A rounded-rect focus ring in lilac, for focus on views that are not blobs. */
    static Drawable ring(float radius, float width) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(radius); g.setColor(0); g.setStroke(Math.round(width), LILAC);
        return g;
    }

    static void ringOn(View v, boolean f) { if (v.getBackground() instanceof BlobDrawable) ((BlobDrawable) v.getBackground()).setRing(f); }
}
