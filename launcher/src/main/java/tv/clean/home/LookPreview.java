package tv.clean.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** A tiny 16:9 sketch of a look (home style or ONCE Live layout) for the pickers in onboarding and Live setup.
 *  Drawn with a handful of rounded rectangles: no screenshots to ship, no bitmaps to decode on a 1 GB stick. */
final class LookPreview extends Drawable {
    final String id;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    LookPreview(String id) { this.id = id; }

    @Override public void draw(Canvas c) {
        float W = getBounds().width(), H = getBounds().height(), x0 = getBounds().left, y0 = getBounds().top;
        float u = W / 160f; // sketch grid: 160 x 90
        c.save(); c.translate(x0, y0);
        fill(c, 0, 0, 160, 90, 6, bg(), u);
        switch (id) {
            case "tvos": case "material": case "mac":
                fill(c, 0, 0, 160, 48, 0, 0x33FFB066, u); // hero
                fill(c, 10, 14, 60, 6, 2, 0xCCFFF6EC, u); fill(c, 10, 24, 40, 4, 2, 0x66FFF6EC, u);
                for (int i = 0; i < 6; i++) fill(c, 10 + i * 24, 56, 20, 12, 3, i == 0 ? 0xFFFFB066 : 0x40FFFFFF, u);
                if ("mac".equals(id)) fill(c, 40, 76, 80, 9, 4, 0x55FFFFFF, u); // dock
                else for (int i = 0; i < 6; i++) fill(c, 10 + i * 24, 74, 20, 10, 3, 0x26FFFFFF, u);
                break;
            case "classic":
                for (int i = 0; i < 5; i++) fill(c, 8 + i * 30, 8, 26, 16, 2, i == 1 ? 0xFFFFB066 : 0x40FFFFFF, u);
                for (int row = 0; row < 3; row++) for (int i = 0; i < 6; i++) fill(c, 8 + i * 25, 32 + row * 19, 21, 14, 2, 0x26FFFFFF, u);
                break;
            case "compact":
                fill(c, 8, 8, 70, 6, 2, 0xCCFFF6EC, u);
                for (int row = 0; row < 4; row++) for (int i = 0; i < 8; i++) fill(c, 8 + i * 18.5f, 22 + row * 16.5f, 15, 13, 3, row == 0 && i == 0 ? 0xFFFFB066 : 0x33FFFFFF, u);
                break;
            case "minimal": // Clean: clock and date top left, pills top right, the app's name over a dock band of four
                fill(c, 0, 0, 160, 90, 0, 0x33B4141E, u);
                fill(c, 9, 7, 26, 10, 2, 0xEEFFFFFF, u); fill(c, 38, 11, 28, 4, 2, 0x88FFFFFF, u);
                for (int i = 0; i < 3; i++) fill(c, 104 + i * 17, 8, 14, 7, 3.5f, 0x40FFFFFF, u);
                fill(c, 9, 44, 30, 7, 2, 0xEEFFFFFF, u);
                fill(c, 6, 55, 148, 26, 6, 0xCC141416, u);
                for (int i = 0; i < 4; i++) fill(c, 10 + i * 36, 59, 32, 18, 3, i == 0 ? 0xFFFFFFFF : 0x55FFFFFF, u);
                fill(c, 10, 86, 32, 4, 2, 0x33FFFFFF, u);
                break;
            case "modern": // Live: list left, detail right
                for (int i = 0; i < 6; i++) fill(c, 6, 8 + i * 13.5f, 62, 11, 3, i == 1 ? 0xFFFFB066 : 0x26FFFFFF, u);
                fill(c, 74, 8, 80, 45, 4, 0x55FFB066, u); fill(c, 74, 58, 60, 5, 2, 0xCCFFF6EC, u);
                fill(c, 74, 67, 44, 4, 2, 0x66FFF6EC, u); fill(c, 74, 76, 30, 8, 4, 0xFFFFF6EC, u);
                break;
            case "grid": // Live: TiviMate-like guide, preview top-right
                fill(c, 6, 6, 70, 6, 2, 0xCCFFF6EC, u); fill(c, 6, 15, 50, 4, 2, 0x66FFF6EC, u);
                fill(c, 104, 6, 50, 28, 3, 0x55FFB066, u);
                for (int row = 0; row < 5; row++) {
                    float y = 40 + row * 10;
                    fill(c, 6, y, 22, 8, 1, 0x40FFFFFF, u);
                    fill(c, 30, y, 40 + (row % 2) * 16, 8, 1, row == 1 ? 0xFFFFB066 : 0x26FFFFFF, u);
                    fill(c, 72 + (row % 2) * 16, y, 82 - (row % 2) * 16, 8, 1, 0x1AFFFFFF, u);
                }
                break;
            case "simple": // Live: full-screen picture, one band with number, name and CH+/CH−
                fill(c, 0, 0, 160, 90, 6, 0x553A6B8C, u);
                fill(c, 8, 66, 144, 18, 4, 0xCC0D0A08, u);
                fill(c, 13, 70, 16, 10, 2, 0xFFFFB066, u); fill(c, 33, 71, 60, 5, 2, 0xEEFFF6EC, u);
                fill(c, 120, 70, 13, 10, 2, 0x55FFFFFF, u); fill(c, 135, 70, 13, 10, 2, 0x55FFFFFF, u);
                break;
        }
        c.restore();
    }

    int bg() { return "material".equals(id) ? 0xFF2D2638 : "classic".equals(id) ? 0xFF15181C : 0xFF0D0A08; }

    void fill(Canvas c, float x, float y, float w, float h, float rad, int color, float u) {
        p.setColor(color); r.set(x * u, y * u, (x + w) * u, (y + h) * u); c.drawRoundRect(r, rad * u, rad * u, p);
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
