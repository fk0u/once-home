package tv.clean.home;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Classic look: the 2013 Apple TV stage. A dark slate top shelf with a soft spotlight, a bright horizon line,
 *  and a glossy black floor below it that the menu tiles sit on. */
final class ClassicStage extends Drawable {
    final float horizon;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Shelf top/bottom and floor top/bottom colours, and the linen photo (Linen variation) or null. */
    final int shelfTop, shelfBottom, floorTop, floorBottom;
    final Bitmap linen;
    ClassicStage(float horizon) { this(horizon, "default", null); }

    /** The Figma variations: Linen (grey linen texture), Black (pure black), Blue (the 2012 blue). */
    ClassicStage(float horizon, String variant, Bitmap linen) {
        this.horizon = horizon; this.linen = "linen".equals(variant) ? linen : null;
        switch (variant) {
            case "black": shelfTop = 0xFF111111; shelfBottom = 0xFF050505; floorTop = 0xFF030303; floorBottom = 0xFF000000; break;
            case "blue": shelfTop = 0xFF3B6EA8; shelfBottom = 0xFF1C3F6E; floorTop = 0xFF15325A; floorBottom = 0xFF0A1A33; break;
            case "linen": shelfTop = 0xFF55585D; shelfBottom = 0xFF2E3034; floorTop = 0xFF1E1F22; floorBottom = 0xFF0E0F10; break;
            default: shelfTop = 0xFF3A3E44; shelfBottom = 0xFF141518; floorTop = 0xFF0B0C0E; floorBottom = 0xFF000000;
        }
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds(); float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return; // no size yet: a gradient of radius 0 throws
        if (linen != null) { // the linen photo under the whole stage, darkened toward the floor
            p.setFilterBitmap(true); c.drawBitmap(linen, null, new RectF(0, 0, w, h), p); // upscaled from half size: smooth, not blocky
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x33000000, 0x66000000, 0xCC000000}, new float[]{0, horizon / h, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        } else {
            p.setShader(new LinearGradient(0, 0, 0, horizon, shelfTop, shelfBottom, Shader.TileMode.CLAMP)); // the shelf
            c.drawRect(0, 0, w, horizon, p);
        }
        p.setShader(new RadialGradient(w * 0.5f, horizon * 0.15f, w * 0.55f, 0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)); // spotlight
        c.drawRect(0, 0, w, horizon, p);
        if (linen == null) {
            p.setShader(new LinearGradient(0, horizon, 0, h, floorTop, floorBottom, Shader.TileMode.CLAMP)); // the floor
            c.drawRect(0, horizon, w, h, p);
        }
        p.setShader(new LinearGradient(0, horizon, 0, horizon + h * 0.18f, 0x1FFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)); // its gloss
        c.drawRect(0, horizon, w, horizon + h * 0.18f, p);
        p.setShader(new LinearGradient(0, 0, w, 0, new int[]{0x00FFFFFF, 0x80FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP)); // horizon line
        c.drawRect(0, horizon - 1, w, horizon + 1, p);
        p.setShader(null);
    }
    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
