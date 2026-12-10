package tv.clean.home;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.content.res.Resources;

/** Liquid-glass material without real-time blur (too costly on a 1 GB stick):
 *  tinted body, a soft sheen on the upper half, and a rim that is bright on top and fades down. */
final class GlassDrawable extends Drawable {
    final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG), sheen = new Paint(Paint.ANTI_ALIAS_FLAG),
            rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    float radius, stroke;
    int fill;

    GlassDrawable(float radius, int fill, float density) {
        this.radius = radius; this.fill = fill; this.stroke = Math.max(1, density);
        body.setColor(fill);
        rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(stroke);
    }

    GlassDrawable fill(int c) { fill = c; body.setColor(c); invalidateSelf(); return this; }

    @Override protected void onBoundsChange(Rect b) {
        r.set(b); r.inset(stroke / 2, stroke / 2);
        if (r.height() <= 0) return;
        sheen.setShader(new LinearGradient(0, r.top, 0, r.top + r.height() * 0.55f, 0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(0, r.top, 0, r.bottom, new int[]{0x8CFFFFFF, 0x26FFFFFF, 0x14FFFFFF}, new float[]{0, 0.35f, 1}, Shader.TileMode.CLAMP));
    }

    /** Classic home style: flat, opaque panels with small corners (a 2017 TV menu), no sheen, no see-through. */
    static boolean solid;
    /** Lite mode (solid, not Classic): the same flat panels on ONCE's warm cocoa instead of Classic's grey. */
    static boolean warm;
    private static final Paint flat = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    static { edge.setStyle(Paint.Style.STROKE); }

    static int opaque(int argb) { // the colour as it would look over the panel base, fully opaque
        int a = argb >>> 24, base = warm ? 0xFF241C18 : 0xFF23272E;
        int r = (((argb >> 16) & 255) * a + ((base >> 16) & 255) * (255 - a)) / 255;
        int g = (((argb >> 8) & 255) * a + ((base >> 8) & 255) * (255 - a)) / 255;
        int b = ((argb & 255) * a + (base & 255) * (255 - a)) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override public void draw(Canvas c) {
        if (solid) {
            float rr = Math.min(radius, 10 * Resources.getSystem().getDisplayMetrics().density);
            int al = flat.getAlpha(); flat.setColor(opaque(fill)); flat.setAlpha(al); // setColor resets alpha
            c.drawRoundRect(r, rr, rr, flat);
            edge.setColor(warm ? 0xFF3D332D : 0xFF3A3F47); edge.setAlpha(al);
            edge.setStrokeWidth(stroke); c.drawRoundRect(r, rr, rr, edge);
            return;
        }
        c.drawRoundRect(r, radius, radius, body);
        c.drawRoundRect(r, radius, radius, sheen);
        c.drawRoundRect(r, radius, radius, rim);
    }

    @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), solid ? Math.min(radius, 10 * Resources.getSystem().getDisplayMetrics().density) : radius); }
    @Override public void setAlpha(int a) { body.setAlpha(a); flat.setAlpha(a); edge.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return solid && flat.getAlpha() == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT; }
}
