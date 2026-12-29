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

    LookPreview(String id) { this.id = id; own = null; }

    private final tech.kousozo.tahoetv.core.MyTheme own; // a theme somebody made: its layout in its own colours
    private android.graphics.Bitmap ownBg;
    LookPreview(tech.kousozo.tahoetv.core.MyTheme t) { id = t.getLayout(); own = t; }

    private void drawOwn(Canvas c, float u) {
        if (ownBg == null) ownBg = Skin.wall(own, 96, 54);
        android.graphics.BitmapShader sh = new android.graphics.BitmapShader(ownBg, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix(); m.setScale(160 * u / 96, 90 * u / 54); sh.setLocalMatrix(m);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); bp.setShader(sh); r.set(0, 0, 160 * u, 90 * u); c.drawRoundRect(r, 6 * u, 6 * u, bp);
        int text = own.getText(), dim = Ui.a(0x88, text), card = own.getSurface(), a = own.getAccent(), f = own.getFocus();
        float q = Math.min(own.getRadius() / 8f, 6), bq = Math.min(own.getButtonRadius() / 6f, 4); java.util.Set<String> no = own.getHidden();
        if (!no.contains("clock") && !"minimal".equals(id)) fill(c, 130, 7, 22, 6, 2, text, u);
        switch (id) {
            case "material":
                fill(c, 8, 6, 44, 8, 4, Ui.a(0x33, text), u); fill(c, 9, 7, 14, 6, 3, own.getButtonFill(), u);
                float up = no.contains("hero") ? 34 : 0; // without the hero the rows move up, as on the Home
                if (up == 0) { fill(c, 6, 19, 148, 30, Math.max(q, 4), card, u); fill(c, 13, 25, 48, 5, 2, text, u); fill(c, 13, 34, 26, 8, bq, own.getButtonFill(), u); }
                for (int i = 0; i < 7; i++) fill(c, 7 + i * 21, 54 - up, 18, 14, q, i == 0 ? f : Ui.a(0x55, i % 2 == 0 ? a : text), u);
                if (!no.contains("channels")) for (int i = 0; i < 4; i++) fill(c, 6 + i * 38, 74 - up, 34, 14, q, card, u);
                break;
            case "minimal":
                if (!no.contains("greeting")) fill(c, 64, 10, 32, 3, 1.5f, dim, u);
                fill(c, 44, 18, 32, 24, 5, text, u); fill(c, 84, 18, 32, 24, 5, text, u); fill(c, 60, 47, 40, 3, 1.5f, dim, u);
                fill(c, 144, 7, 9, 9, bq, card, u);
                fill(c, 32, 66, 96, 19, Math.max(q, 3), card, u);
                for (int i = 0; i < 6; i++) fill(c, 36.5f + i * 15, 69.5f, 12, 12, q, i == 0 ? f : Ui.a(0x55, i % 2 == 0 ? a : text), u);
                break;
            default:
                if (!no.contains("greeting")) fill(c, 10, 12, 30, 3, 1.5f, dim, u);
                if (!no.contains("hero")) { fill(c, 10, 34, 62, 8, 2, text, u); fill(c, 10, 46, 24, 8, bq, own.getButtonFill(), u); }
                fill(c, 6, 62, 148, 23, Math.max(q, 3), Ui.a(own.getGlass() ? 0xB0 : 0xFF, card), u);
                for (int i = 0; i < 6; i++) fill(c, 11 + i * 23.6f, 67, 20, 13, q, i == 0 ? f : Ui.a(0x55, i % 2 == 0 ? a : text), u);
        }
    }

    @Override public void draw(Canvas c) {
        float W = getBounds().width(), H = getBounds().height(), x0 = getBounds().left, y0 = getBounds().top;
        float u = W / 160f; // sketch grid: 160 x 90
        c.save(); c.translate(x0, y0);
        if (own != null) { drawOwn(c, u); c.restore(); return; }
        fill(c, 0, 0, 160, 90, 6, bg(), u);
        switch (id) {
            case "material": // Material Flow: tab pill, a violet-to-pink hero blob, coloured app blobs, wave cards
                fill(c, 8, 6, 52, 8, 4, 0x2EFFFFFF, u); fill(c, 9, 7, 16, 6, 3, 0xFFE4C6FF, u);
                fill(c, 6, 18, 148, 30, 12, 0xFF5A2E8C, u); fill(c, 92, 18, 62, 30, 12, 0xFFE47CB8, u); fill(c, 128, 32, 26, 16, 8, 0xFFF39E6C, u);
                { int[] t = {0xFF7E67C9, 0xFFF2655C, 0xFFF5D06C, 0xFF5FAE7E, 0xFF8C5BEF, 0xFFF6C45C, 0xFF5490F0};
                  for (int i = 0; i < 7; i++) fill(c, 7 + i * 21, 54, 18, 14, 6, t[i], u); }
                fill(c, 6, 74, 34, 16, 4, 0xFF9A86F0, u); fill(c, 44, 74, 34, 16, 4, 0xFFF19AB8, u); fill(c, 82, 74, 34, 16, 4, 0xFF8CA4F6, u); fill(c, 120, 74, 34, 16, 4, 0xFF8ACFA4, u);
                break;
            case "tvos": case "mac":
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
            case "minimal": // Clean: the wallpaper, a large clock in the middle, one button and a dock of icons
                fill(c, 0, 0, 160, 90, 6, 0xFF3E5C76, u); fill(c, 0, 46, 160, 44, 6, 0xFF2B4030, u);
                fill(c, 64, 10, 32, 3, 1.5f, 0x99FFFFFF, u);
                fill(c, 44, 18, 32, 24, 5, 0xF2FFFFFF, u); fill(c, 84, 18, 32, 24, 5, 0xF2FFFFFF, u);
                fill(c, 60, 47, 40, 3, 1.5f, 0x99FFFFFF, u);
                fill(c, 144, 7, 9, 9, 4.5f, 0x66FFFFFF, u);
                fill(c, 32, 66, 96, 19, 6, 0x59101014, u);
                for (int i = 0; i < 6; i++) fill(c, 36.5f + i * 15, 69.5f, 12, 12, 3, i == 0 ? 0xFFFFFFFF : 0x73FFFFFF, u);
                break;
            case "nothing": // a clock face, two square cards, four short cuts and round icons; one red dot
                fill(c, 9, 20, 34, 34, 17, 0xFF1B1B1D, u); fill(c, 25.2f, 27, 1.6f, 11, 0.8f, 0xFFFFFFFF, u); fill(c, 26, 36.2f, 9, 1.6f, 0.8f, 0xFFFFFFFF, u); fill(c, 24.5f, 35.5f, 3, 3, 1.5f, 0xFFD71921, u);
                fill(c, 9, 8, 22, 5, 1, 0xF2FFFFFF, u); fill(c, 144, 7, 7, 7, 3.5f, 0xFF1B1B1D, u);
                for (int k = 0; k < 2; k++) { float x = 47 + k * 38; fill(c, x, 20, 34, 34, 5, 0xFF1B1B1D, u); fill(c, x + 5, 25, 12, 2, 1, 0x99FFFFFF, u); fill(c, x + 5, 48, 16, 2, 1, 0x66FFFFFF, u); // the figures, in dots
                    for (int i = 0; i < 6; i++) for (int j = 0; j < 4; j++) if ((i * 5 + j * 3 + k) % 4 != 0) fill(c, x + 5 + i * 3.4f, 31 + j * 3.4f, 2.4f, 2.4f, 1.2f, 0xFFFFFFFF, u); }
                fill(c, 74, 25, 2.6f, 2.6f, 1.3f, 0xFFD71921, u);
                for (int i = 0; i < 4; i++) fill(c, 123, 20 + i * 9.1f, 28, 6.7f, 3.3f, 0xFF1B1B1D, u);
                fill(c, 9, 61, 2, 2, 1, 0xFFD71921, u); fill(c, 13, 61, 18, 2, 1, 0xCCFFFFFF, u);
                for (int i = 0; i < 9; i++) fill(c, 9 + i * 16, 67, 14, 14, 7, i == 0 ? 0xFFFFFFFF : 0xFF1B1B1D, u);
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

    int bg() { return "material".equals(id) ? 0xFF221627 : "classic".equals(id) ? 0xFF15181C : "nothing".equals(id) ? 0xFF000000 : 0xFF0D0A08; }

    void fill(Canvas c, float x, float y, float w, float h, float rad, int color, float u) {
        p.setColor(color); r.set(x * u, y * u, (x + w) * u, (y + h) * u); c.drawRoundRect(r, rad * u, rad * u, p);
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
