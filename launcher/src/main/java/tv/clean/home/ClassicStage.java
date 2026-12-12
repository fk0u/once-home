package tv.clean.home;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Classic look: the 2013 Apple TV stage. A dark slate top shelf with a soft spotlight, a bright horizon line,
 *  and a glossy black floor below it that the menu tiles sit on. */
final class ClassicStage extends Drawable {
    final float horizon;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    ClassicStage(float horizon) { this.horizon = horizon; }

    @Override public void draw(Canvas c) {
        Rect b = getBounds(); float w = b.width(), h = b.height();
        p.setShader(new LinearGradient(0, 0, 0, horizon, 0xFF3A3E44, 0xFF141518, Shader.TileMode.CLAMP)); // the shelf
        c.drawRect(0, 0, w, horizon, p);
        p.setShader(new RadialGradient(w * 0.5f, horizon * 0.15f, w * 0.55f, 0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)); // spotlight
        c.drawRect(0, 0, w, horizon, p);
        p.setShader(new LinearGradient(0, horizon, 0, h, 0xFF0B0C0E, 0xFF000000, Shader.TileMode.CLAMP)); // the floor
        c.drawRect(0, horizon, w, h, p);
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
