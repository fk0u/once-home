package tv.clean.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.Calendar;
import java.util.TimeZone;

/** The round clock of the Nothing look: a disc, twelve dots, two hands and a red second hand. Only this view is drawn again
 *  each second, and only while it is on screen; on a slow box ([seconds] off) once a minute. */
final class Dial extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TimeZone zone; private final int face, ink, red; private final boolean seconds;
    private int ring; // the colour of the ring around it, 0 = none

    Dial(Context c, int face, int ink, int red, boolean seconds) {
        super(c);
        this.face = face; this.ink = ink; this.red = red; this.seconds = seconds; zone = Prayer.tz(c);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    void ring(int color) { if (ring != color) { ring = color; invalidate(); } }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()), m = s / 2f, edge = s * 0.012f;
        long ms = System.currentTimeMillis(); Calendar now = Calendar.getInstance(zone); now.setTimeInMillis(ms);
        c.translate(getWidth() / 2f, getHeight() / 2f);
        p.setStyle(Paint.Style.FILL);
        if (ring != 0) { p.setColor(ring); c.drawCircle(0, 0, m, p); p.setColor(0xFF000000 | face); c.drawCircle(0, 0, m - edge, p); }
        else if (face != 0) { p.setColor(face); c.drawCircle(0, 0, m, p); }
        for (int i = 0; i < 60; i++) {
            if (i % 5 != 0 && s < 700) continue; // the minute dots are for the large clock
            double a = Math.toRadians(i * 6); float r = m * 0.86f;
            p.setColor(Ui.a(i % 15 == 0 ? 0xFF : i % 5 == 0 ? 0x99 : 0x40, ink));
            c.drawCircle(r * (float) Math.sin(a), -r * (float) Math.cos(a), s * (i % 15 == 0 ? 0.017f : i % 5 == 0 ? 0.011f : 0.005f), p);
        }
        float min = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f, hour = now.get(Calendar.HOUR) + min / 60f;
        hand(c, hour * 30, m * 0.44f, s * 0.042f, ink, 0);
        hand(c, min * 6, m * 0.68f, s * 0.026f, ink, 0);
        if (seconds) hand(c, now.get(Calendar.SECOND) * 6, m * 0.76f, s * 0.009f, red, m * 0.16f);
        p.setStyle(Paint.Style.FILL); p.setColor(red); c.drawCircle(0, 0, s * 0.028f, p);
        if (isShown()) postInvalidateDelayed(seconds ? 1000 - ms % 1000 : 60_000 - ms % 60_000);
    }

    private void hand(Canvas c, float degrees, float length, float width, int color, float tail) {
        double a = Math.toRadians(degrees); float x = (float) Math.sin(a), y = -(float) Math.cos(a);
        p.setColor(color); p.setStrokeWidth(width); c.drawLine(-x * tail, -y * tail, x * length, y * length, p);
    }

    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); if (v == VISIBLE) invalidate(); }
    @Override protected void onVisibilityChanged(View of, int v) { super.onVisibilityChanged(of, v); if (v == VISIBLE) invalidate(); }
}
