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

    /** Surface skins (#272 follow-up). Only the default look (tvOS) is liquid glass; every other look draws
     *  flat, opaque surfaces, which are also cheaper on 1 GB sticks. */
    static final int GLASS = 0, LITE = 1, MATERIAL = 2, FLAT2013 = 3, ONEUI = 4, MAC = 5, CUSTOM = 6;
    static int skin = GLASS;
    /** True for every skin but glass: kept for callers that only ask "flat or not". */
    static boolean solid;
    private static final Paint flat = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    static { edge.setStyle(Paint.Style.STROKE); }

    static void skin(int s) { skin = s; solid = s != GLASS; }

    private static int own = 0xFF241C18; private static float ownCorner = 28; private static boolean frost;
    /** The viewer's own theme: its surface colour and corner (px on a 1080p screen); [glass] lets the background through a little. */
    static void custom(int surface, float corner, boolean glass) { own = surface; ownCorner = corner; frost = glass; skin(CUSTOM); }

    /** The panel colour each skin mixes translucent fills onto. */
    static int base() {
        switch (skin) {
            case MATERIAL: return 0xFF2D2638; // Material 3 Expressive: a richer, violet-tinted surface container
            case FLAT2013: return 0xFF2E3238; // 2013 Apple TV: flat slate
            case ONEUI: return 0xFF1F1F23;    // One UI: near-black cards
            case MAC: return 0xFF2C2C2E;      // macOS dark window
            case CUSTOM: return own;
            default: return 0xFF241C18;       // Lite: ONCE's warm cocoa
        }
    }

    static int opaque(int argb) { // the colour as it would look over the panel base, fully opaque
        int a = argb >>> 24, base = base();
        int r = (((argb >> 16) & 255) * a + ((base >> 16) & 255) * (255 - a)) / 255;
        int g = (((argb >> 8) & 255) * a + ((base >> 8) & 255) * (255 - a)) / 255;
        int b = ((argb & 255) * a + (base & 255) * (255 - a)) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Corner radius per skin: Material and One UI keep big round corners, 2013 is nearly square, Mac and Lite in between. */
    float corner() {
        float dp = Resources.getSystem().getDisplayMetrics().density;
        boolean round = r.height() > 0 && radius >= r.height() / 2f - 1; // circles and pills stay round in every skin but 2013
        if (round && skin != FLAT2013) return radius;
        switch (skin) {
            case MATERIAL: return Math.max(radius, Math.min(28 * dp, r.height() / 2)); // M3 Expressive: extra-large rounded shapes
            case ONEUI: return Math.max(radius, Math.min(24 * dp, r.height() / 2));
            case FLAT2013: return Math.min(radius, 4 * dp);
            case MAC: return Math.min(radius, 12 * dp);
            case CUSTOM: return Math.min(ownCorner * Resources.getSystem().getDisplayMetrics().widthPixels / 1920f, r.height() / 2);
            default: return Math.min(radius, 10 * dp);
        }
    }

    /** Hairline edge colour, or 0 for none (Material and One UI use tone, not lines). */
    static int edgeColor() {
        switch (skin) {
            case MAC: return 0xFF48484A;
            case LITE: return 0xFF3D332D;
            case CUSTOM: return 0x1FFFFFFF;
            case FLAT2013: return 0x00000000;
            default: return 0;
        }
    }

    @Override public void draw(Canvas c) {
        if (skin != GLASS) {
            float rr = corner();
            int al = flat.getAlpha(), see = skin == CUSTOM && frost ? 0xC4 + 0x3B * (fill >>> 24) / 255 : 255; // glass: the more solid the fill, the less shows through
            flat.setColor(opaque(fill)); flat.setAlpha(al * see / 255); // setColor resets alpha
            c.drawRoundRect(r, rr, rr, flat); flat.setAlpha(al);
            if (see < 255) { sheen.setAlpha(al); c.drawRoundRect(r, rr, rr, sheen); }
            int ec = edgeColor();
            if (ec != 0) { edge.setColor(ec); edge.setAlpha(al * (ec >>> 24) / 255); edge.setStrokeWidth(stroke); c.drawRoundRect(r, rr, rr, edge); }
            return;
        }
        c.drawRoundRect(r, radius, radius, body);
        c.drawRoundRect(r, radius, radius, sheen);
        c.drawRoundRect(r, radius, radius, rim);
    }

    @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), skin != GLASS ? corner() : radius); }
    @Override public void setAlpha(int a) { body.setAlpha(a); flat.setAlpha(a); edge.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return solid && !(frost && skin == CUSTOM) && flat.getAlpha() == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT; }
}
