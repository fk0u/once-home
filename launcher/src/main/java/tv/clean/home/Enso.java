package tv.clean.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** The ONCE mark drawn live: the ensō of ichi-go ichi-e (docs/brand/build-icons.sh has the same geometry).
 *  On the 256 grid it is circle C1 (128,128) r100 minus circle C2 (138,120) r76, opened by a 44° gap at the
 *  top right, with the ember (124,140) r26 inside.
 *  [reveal] 0..1 paints the stroke like a brush (round head following the stroke), [ember] 0..1 scales the
 *  ember in, [spin] rotates the ring in degrees (the loader). One Path, built once; drawing allocates nothing. */
final class Enso extends View {
    private static final float START = -28.0f, SWEEP = 316f; // gap from -72° to -28°, the stroke runs clockwise
    float reveal = 1f, ember = 1f, spin = 0f, glow = 0f;
    private final Path ring = new Path(), wedge = new Path();
    private final Paint amber = new Paint(Paint.ANTI_ALIAS_FLAG), coral = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(-200, -200, 456, 456);

    Enso(Context c) {
        super(c);
        amber.setColor(Ui.ACCENT); coral.setColor(tech.kousozo.tahoetv.core.Brand.WARM); halo.setColor(tech.kousozo.tahoetv.core.Brand.WARM);
        Path outer = new Path(), inner = new Path();
        outer.addCircle(128, 128, 100, Path.Direction.CW);
        inner.addCircle(138, 120, 76, Path.Direction.CW);
        ring.op(outer, inner, Path.Op.DIFFERENCE);
    }

    void set(float reveal, float ember) { this.reveal = reveal; this.ember = ember; invalidate(); }

    /** Distance from C1 to the inner edge (C2) along angle a, so the brush head fits the local stroke width. */
    private static float innerAt(double a) {
        double dx = Math.cos(a), dy = Math.sin(a), b = dx * -10 + dy * 8; // (C1 - C2) · d
        return (float) (-b + Math.sqrt(b * b + 76 * 76 - 164));
    }

    private void cap(Canvas c, float deg) {
        double a = Math.toRadians(deg); float s = innerAt(a), mid = (100 + s) / 2f, r = (100 - s) / 2f;
        c.drawCircle(128 + (float) Math.cos(a) * mid, 128 + (float) Math.sin(a) * mid, r, amber);
    }

    @Override protected void onDraw(Canvas c) {
        float k = Math.min(getWidth(), getHeight()) / 256f;
        c.save();
        c.translate((getWidth() - 256 * k) / 2f, (getHeight() - 256 * k) / 2f); c.scale(k, k);
        if (glow > 0) { halo.setAlpha((int) (60 * glow)); c.drawCircle(124, 140, 26 + 30 * glow, halo); }
        c.save(); c.rotate(spin, 128, 128);
        if (reveal > 0) {
            float sweep = SWEEP * Math.min(1f, reveal);
            wedge.rewind(); wedge.moveTo(128, 128); wedge.arcTo(box, START, sweep); wedge.close();
            c.save(); c.clipPath(wedge); c.drawPath(ring, amber); c.restore();
            cap(c, START); cap(c, START + sweep); // round ends, like the A12 caps of the static mark
        }
        c.restore();
        if (ember > 0) c.drawCircle(124, 140, 26 * ember, coral);
        c.restore();
    }
}
