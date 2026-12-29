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
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import tech.kousozo.tahoetv.core.MyTheme;

/** How a theme looks beyond its Home. Settings, Control Center, the profile picker and every sheet ask here for their
 *  background, the shape and colours of a control, and the ink on it, so each theme has one language on every screen:
 *  tvOS = liquid glass, Material Flow = plum with tonal shapes and a lilac focus, Clean = the softened wallpaper with
 *  white capsules, Classic = the slate list menus of the 2013 Apple TV with a blue selection bar. */
final class Look {
    private Look() {}
    static final int TVOS = 0, FLOW = 1, CLEAN = 2, CLASSIC = 3;

    static int of(Context c) {
        if (TvViewer.simpleMode(c)) return TVOS;
        switch (Cfg.p(c).getString("home_style", "tvos")) {
            case "material": return FLOW;
            case "minimal": case "nothing": return CLEAN; // Nothing is built like Clean, in its own colours
            case "classic": return CLASSIC;
            default: return TVOS;
        }
    }

    /** The Nothing look: Clean's shapes in black, white and one red, with nothing behind them. */
    static boolean dot(Context c) { return "nothing".equals(Cfg.p(c).getString("home_style", "tvos")); }

    // ------------------------------------------------------------------ backgrounds

    /** The full-screen background of Settings, search, the picker and the other pages. */
    static Drawable page(Home h) {
        if (dot(h)) return new android.graphics.drawable.ColorDrawable(Ui.BG_TOP);
        switch (of(h)) {
            case FLOW: return Flow.sheet();
            case CLEAN: return soft(h);
            case CLASSIC: return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.BG_TOP, Ui.BG_BOTTOM});
            default: return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ui.BG_TOP, Ui.BG_BOTTOM});
        }
    }

    /** The same for the information pages (weather, prayer times, connect); on tvOS they are [dim] over the Home. */
    static Drawable page(Context c, int dim) { return of(c) == TVOS || !(c instanceof Home) ? new android.graphics.drawable.ColorDrawable(dim) : page((Home) c); }

    /** A card or label that holds text on such a page; [glass] is its fill on tvOS. Classic has no cards: its lists lie on the page. */
    static Drawable panel(Context c, float radius, int glass) {
        int look = of(c); MyTheme own = Skin.on(c);
        if (look == TVOS || Ui.highContrast(c)) return new GlassDrawable(radius, glass, Ui.dp(c, 1));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(look == CLASSIC ? Math.min(radius, Ui.dp(c, 3)) : radius);
        g.setColor(own != null ? Ui.a(own.getGlass() ? 0xC4 : 0xFF, own.getSurface()) : look == FLOW ? Ui.a(0xD9, Flow.SURFACE) : look == CLASSIC ? 0 : 0x47101014);
        return g;
    }

    private static Bitmap softOf, softBm;
    /** The wallpaper out of focus under a dark veil. Blurred once from a tiny copy, so it costs a slow box nothing per frame. */
    private static Drawable soft(Home h) {
        Bitmap wall = h.hero == null ? null : h.hero.wallBitmap;
        if (wall == null || wall.isRecycled()) return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Tile.blend(Ui.BG_TOP | 0xFF000000, 0xFF000000, 0.3f), 0xFF0B0B0D});
        if (wall != softOf) { softBm = blur(wall, 160, 90, 5); softOf = wall; }
        BitmapDrawable d = new BitmapDrawable(h.getResources(), softBm); d.setFilterBitmap(true);
        return new LayerDrawable(new Drawable[]{d, new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x8C0B0B0E, 0xB30B0B0E})});
    }

    private static Bitmap blur(Bitmap src, int w, int h, int r) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Bitmap from = android.os.Build.VERSION.SDK_INT >= 26 && src.getConfig() == Bitmap.Config.HARDWARE ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
        Rect in = new Rect(0, 0, from.getWidth(), from.getHeight()); // centre crop to 16:9, as Home shows it
        if (in.width() * h > in.height() * w) { int cw = in.height() * w / h; in.left = (in.right - cw) / 2; in.right = in.left + cw; } else { int ch = in.width() * h / w; in.top = (in.bottom - ch) / 2; in.bottom = in.top + ch; }
        new Canvas(b).drawBitmap(from, in, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] a = new int[w * h], t = new int[w * h];
        b.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) { box(a, t, w, h, r); box(t, a, h, w, r); } // each pass blurs one way and turns the picture; two turns put it back
        b.setPixels(a, 0, w, 0, 0, w, h);
        return b;
    }

    /** A running average along the rows, written out turned by 90 degrees. */
    private static void box(int[] in, int[] out, int w, int h, int r) {
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int sr = 0, sg = 0, sb = 0, o = y * w;
            for (int i = -r; i <= r; i++) { int p = in[o + Math.max(0, Math.min(w - 1, i))]; sr += p >> 16 & 255; sg += p >> 8 & 255; sb += p & 255; }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | sr / n << 16 | sg / n << 8 | sb / n;
                int add = in[o + Math.min(w - 1, x + r + 1)], sub = in[o + Math.max(0, x - r)];
                sr += (add >> 16 & 255) - (sub >> 16 & 255); sg += (add >> 8 & 255) - (sub >> 8 & 255); sb += (add & 255) - (sub & 255);
            }
        }
    }

    // ------------------------------------------------------------------ controls

    /** Text and icon colour on a control. */
    static int ink(Context c, boolean focused, boolean on) {
        if (focused && Ui.highContrast(c)) return Ui.INK;
        MyTheme own = Skin.on(c);
        switch (of(c)) {
            case FLOW: return focused ? Flow.ON_LILAC : Flow.TEXT;
            case CLASSIC: return focused && own != null ? own.getButtonInk() : Ui.TEXT;
            default: return focused ? own != null ? own.getButtonInk() : Ui.INK : Ui.TEXT;
        }
    }

    /** The quieter second line on the same control. */
    static int ink2(Context c, boolean focused, boolean on) { return Ui.a(focused ? 0xC4 : 0xB8, ink(c, focused, on)); }

    /** The background of one control: call {@link Face#set} when it gains or loses the focus. */
    static Face face(Context c, float radius) { return new Face(c, radius); }

    static final class Face extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF(); private final Path path = new Path();
        private final int look; private final float radius, u; private final boolean hc; private final MyTheme own; private final GlassDrawable glass; private final boolean dot;
        private int base = 0x26FFFFFF; private boolean focused, on; private int shape = -1; private boolean first = true, last = true, joined, bare;

        Face(Context c, float radius) {
            look = of(c); this.radius = radius; u = c.getResources().getDisplayMetrics().widthPixels / 1920f; hc = Ui.highContrast(c); own = Skin.on(c); dot = dot(c);
            glass = look == TVOS || hc ? new GlassDrawable(radius, base, hc ? 2 * Ui.dp(c, 1) : 0) : null;
            line.setStyle(Paint.Style.STROKE);
        }

        /** tvOS only: the fill of a control that is not focused. */
        Face base(int argb) { base = argb; return paint(); }
        /** Material Flow: a round button takes one of the expressive shapes while it is focused. */
        Face shape(int kind) { shape = kind; return this; }
        /** Nothing is drawn until it is chosen or focused. */
        Face bare() { bare = true; base = 0; return this; }
        /** Part of a list: only the outer corners of the first and last row are large. */
        Face joined(boolean first, boolean last) { joined = true; this.first = first; this.last = last; return paint(); }
        Face set(boolean focused, boolean on) { this.focused = focused; this.on = on; return paint(); }

        private Face paint() {
            if (glass != null) glass.fill(hc ? (focused ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : 0xF2000000) : focused ? own != null ? own.getButtonFill() : Ui.a(0xF2, Ui.TEXT) : on ? 0x2E5CD1FF : base);
            build(); invalidateSelf();
            return this;
        }

        private int fill() {
            switch (look) {
                case FLOW: return focused ? Flow.LILAC : on ? Tile.blend(Flow.VIOLET, Flow.BG, 0.12f) | 0xFF000000 : Ui.a(0xF2, Flow.SURFACE);
                case CLEAN: if (dot && !focused) return on ? Ui.a(0x2E, own.getText()) : own.getSurface(); return focused ? own != null ? own.getButtonFill() : 0xFAFFFFFF : on ? 0x61FFFFFF : 0x29FFFFFF;
                default: return 0; // Classic: no box, a line between the rows and the bar under the focus
            }
        }

        @Override protected void onBoundsChange(Rect r) { b.set(r); if (glass != null) glass.setBounds(r); build(); }

        private void build() {
            path.reset();
            if (b.isEmpty() || glass != null) return;
            p.setShader(null); p.setColor(look == CLASSIC ? 0xFF000000 : fill()); // the bar's own shader needs a solid paint
            float half = Math.min(b.width(), b.height()) / 2f;
            if (look == CLASSIC) {
                if (focused) p.setShader(own != null ? new LinearGradient(0, b.top, 0, b.bottom, own.getButtonFill(), own.getButtonFill(), Shader.TileMode.CLAMP)
                        : new LinearGradient(0, b.top, 0, b.bottom, new int[]{0xFF8FC3F7, 0xFF3E8BE4, 0xFF2467C4, 0xFF2F7BDC}, new float[]{0f, 0.48f, 0.52f, 1f}, Shader.TileMode.CLAMP)); // the glossy bar
                path.addRoundRect(b, 4 * u, 4 * u, Path.Direction.CW);
            } else if (look == FLOW && shape >= 0 && focused) path.addPath(Flow.shape(shape, b.left, b.top, b.width(), b.height()));
            else if (look == FLOW && joined && !focused) {
                float big = Math.min(half, radius), small = Math.min(half, 10 * u), t = first ? big : small, e = last ? big : small;
                path.addRoundRect(b, new float[]{t, t, t, t, e, e, e, e}, Path.Direction.CW);
            } else {
                float r = look == FLOW ? focused || on ? half : Math.min(half, radius) : Math.min(half, radius); // Material Flow: a control that is on or focused turns into a pill
                if (look == FLOW && b.height() > 150 * u && b.width() > b.height()) r = Math.min(half, focused || on ? 64 * u : radius); // big tiles stay tiles
                if (own != null) r = Math.min(half, own.getButtonRadius() * u * 1.4f);
                path.addRoundRect(b, r, r, Path.Direction.CW);
            }
        }

        @Override public void draw(Canvas c) {
            if (bare && !focused && !on && base >>> 24 == 0) return;
            if (glass != null) { glass.draw(c); return; }
            if (look == CLASSIC && !focused) { if (!last || !joined) { line.setColor(0x24FFFFFF); line.setStrokeWidth(Math.max(1, u)); c.drawLine(b.left, b.bottom, b.right, b.bottom, line); } return; }
            c.drawPath(path, p);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** The picture for one profile: a round photo in Clean, an expressive shape in Material Flow, square corners in Classic. */
    static Path portrait(int look, int i, float size) {
        Path p = new Path();
        if (look == FLOW) return Flow.shape(new int[]{1, 4, 2, 3}[i % 4], 0, 0, size, size);
        if (look == CLEAN) { p.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW); return p; }
        float r = look == CLASSIC ? size * 0.02f : size * 0.28f;
        p.addRoundRect(0, 0, size, size, r, r, Path.Direction.CW);
        return p;
    }

    /** Recolours the texts and icons on a row for its new background. Views tagged "keep" are left alone, "2" is the second line. */
    static void repaint(android.view.View v, int ink, int ink2) {
        if ("keep".equals(v.getTag())) return;
        if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor("2".equals(v.getTag()) ? ink2 : ink);
        else if (v instanceof android.widget.ImageView && "g".equals(v.getTag())) ((android.widget.ImageView) v).setImageTintList(Ui.tint(ink));
        else if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) repaint(((android.view.ViewGroup) v).getChildAt(i), ink, ink2);
    }
}
