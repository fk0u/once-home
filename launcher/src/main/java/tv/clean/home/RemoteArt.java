package tv.clean.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import tech.kousozo.tahoetv.core.AppPack;
import tech.kousozo.tahoetv.core.DeviceBook;

/** This TV's remote, drawn from [DeviceBook]: a key lights up while it is the last one pressed, and keeps a ring once it was tried. */
final class RemoteArt extends View {
    private static final Map<String, Path> GLYPHS = new HashMap<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG); // text in millimetres: no rounding to whole pixels
    private final RectF r = new RectF(); private final Path path = new Path();
    private DeviceBook.Remote remote; private String lit = "";
    final Set<String> tried = new HashSet<>();

    RemoteArt(Context c, DeviceBook.Remote remote) { super(c); this.remote = remote; line.setStyle(Paint.Style.STROKE); line.setStrokeJoin(Paint.Join.ROUND); p.setTextAlign(Paint.Align.CENTER); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

    /** The remote that came with this TV, or the one its viewer picked. */
    static DeviceBook.Remote mine(Context c) {
        String own = Cfg.p(c).getString("remote_look", "");
        if (!own.isEmpty()) return DeviceBook.remote(own);
        DeviceBook.Device d = DeviceBook.find(Build.MANUFACTURER, Build.MODEL);
        return DeviceBook.remote(d == null ? "standard" : d.remote);
    }

    void show(DeviceBook.Remote remote) { this.remote = remote; lit = ""; invalidate(); }
    DeviceBook.Remote remote() { return remote; }
    /** Lights the key of a key code; null when this remote's picture has none. */
    DeviceBook.Key light(int code) {
        DeviceBook.Key k = DeviceBook.key(remote, code); lit = k == null ? "" : k.kind.name;
        if (k != null) tried.add(lit);
        invalidate();
        return k;
    }

    static Path glyph(String name) { Path g = GLYPHS.get(name); if (g == null) GLYPHS.put(name, g = Pack.shape(DeviceBook.glyph(name))); return g; }

    /** A key's own sign: its glyph, the app it opens, or its letters. [size] is the box it fits in. */
    static void sign(Context c, Canvas cv, Paint p, DeviceBook.KeyKind k, float cx, float cy, float size, int ink) {
        p.setColor(ink); p.setStyle(Paint.Style.FILL); p.setShader(null);
        if (k.app != null) {
            for (AppPack.Art a : AppPack.getAll()) if (a.id.equals(k.app)) { Drawable m = new Pack.Mark(c, a, ink); int h = Math.round(size / 2); m.setBounds(Math.round(cx) - h, Math.round(cy) - h, Math.round(cx) + h, Math.round(cy) + h); m.draw(cv); }
        } else if (k.glyph != null) { cv.save(); cv.translate(cx - size / 2, cy - size / 2); cv.scale(size / 24f, size / 24f); cv.drawPath(glyph(k.glyph), p); cv.restore(); }
        else if (k.text != null) {
            p.setTypeface(Ui.font(c, 700)); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(size * (k.text.length() > 2 ? 0.62f : k.text.length() > 1 ? 0.8f : 1.05f));
            cv.drawText(k.text, cx, cy - (p.descent() + p.ascent()) / 2, p);
        }
    }

    @Override protected void onDraw(Canvas cv) {
        super.onDraw(cv);
        DeviceBook.Remote m = remote; float s = Math.min((getWidth() - 8f) / (m.w + 3f), (getHeight() - 8f) / m.h);
        boolean light = AppPack.luminance(m.body) > 0.4;
        cv.save(); cv.translate((getWidth() - m.w * s) / 2f, (getHeight() - m.h * s) / 2f); cv.scale(s, s);
        for (DeviceBook.Key k : m.keys) if (k.shape == DeviceBook.Shape.SIDE_UPPER || k.shape == DeviceBook.Shape.SIDE_LOWER) { r.set(k.x - 1.5f, k.y + 0.25f, k.x + k.w, k.y + k.h - 0.25f); fill(cv, k, m.keyFill, 1f); }
        p.setShader(new LinearGradient(0, 0, m.w, m.h * 0.35f, AppPack.mix(m.body, 0xFFFFFFFF, light ? 0.5 : 0.13), m.body, Shader.TileMode.CLAMP));
        r.set(0, 0, m.w, m.h); cv.drawRoundRect(r, m.round, m.round, p); p.setShader(null);
        line.setStrokeWidth(0.35f); line.setColor(light ? 0x33000000 : 0x40FFFFFF); r.inset(0.2f, 0.2f); cv.drawRoundRect(r, m.round, m.round, line);
        for (DeviceBook.Key k : m.keys) key(cv, m, k);
        cv.restore();
    }

    /** The theme's accent; on a remote it would vanish on, the remote's own dark ink. */
    private boolean plain() { return AppPack.contrast(Ui.ACCENT, remote.body) < 1.6; }
    private int accent() { return plain() ? remote.ink : Ui.ACCENT; }
    private int onAccent() { return plain() ? remote.body : Ui.ON_ACCENT; }

    /** An app button's mark in the app's own colour, as dark or light as its ground needs. */
    private static int brand(DeviceBook.KeyKind k, boolean onLight, int or) {
        if (k.app != null) for (AppPack.Art a : AppPack.getAll()) if (a.id.equals(k.app)) return AppPack.paint(a, onLight ? "light" : "dark").ink;
        return or;
    }

    /** One key's ground in [r]: lit, or its own colour with a ring once it was tried. */
    private void fill(Canvas cv, DeviceBook.Key k, int color, float round) {
        boolean on = k.kind.name.equals(lit); p.setStyle(Paint.Style.FILL); p.setShader(null);
        if (on) { p.setColor(Ui.a(0x40, accent())); RectF g = new RectF(r); g.inset(-1.6f, -1.6f); cv.drawRoundRect(g, round + 1.6f, round + 1.6f, p); }
        p.setColor(on ? accent() : color); cv.drawRoundRect(r, round, round, p);
        if (!on && tried.contains(k.kind.name)) { line.setStrokeWidth(0.7f); line.setColor(accent()); RectF g = new RectF(r); g.inset(0.35f, 0.35f); cv.drawRoundRect(g, round, round, line); }
    }

    private void key(Canvas cv, DeviceBook.Remote m, DeviceBook.Key k) {
        boolean on = k.kind.name.equals(lit); float cx = k.x + k.w / 2, cy = k.y + k.h / 2; r.set(k.x, k.y, k.x + k.w, k.y + k.h);
        int ink = on ? onAccent() : k.kind.ink != 0 ? k.kind.ink : m.ink;
        switch (k.shape) {
            case ROUND:
                fill(cv, k, k.kind.fill != 0 ? k.kind.fill : m.keyFill, k.w / 2); sign(getContext(), cv, p, k.kind, cx, cy, k.w * (k.kind.app != null ? 0.62f : 0.52f), on ? ink : brand(k.kind, AppPack.luminance(m.body) > 0.4, ink)); break;
            case PILL: {
                boolean app = k.kind.app != null || k.kind.help.equals("app") && !"VOD".equals(k.kind.text);
                fill(cv, k, app ? 0xFFF4F4F2 : m.keyFill, k.h / 2); sign(getContext(), cv, p, k.kind, cx, cy, k.h * (app && k.kind.app != null ? 0.74f : 0.62f), on ? onAccent() : app ? brand(k.kind, true, 0xFF26282C) : ink); break;
            }
            case UPPER: case LOWER: {
                boolean up = k.shape == DeviceBook.Shape.UPPER; float d = k.w / 2; p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(on ? accent() : m.keyFill);
                path.reset(); path.addRoundRect(r, up ? new float[]{d, d, d, d, 0, 0, 0, 0} : new float[]{0, 0, 0, 0, d, d, d, d}, Path.Direction.CW); cv.drawPath(path, p);
                if (!on && tried.contains(k.kind.name)) {
                    RectF g = new RectF(r); g.inset(0.35f, 0.35f); path.reset(); path.addRoundRect(g, up ? new float[]{d, d, d, d, 0, 0, 0, 0} : new float[]{0, 0, 0, 0, d, d, d, d}, Path.Direction.CW);
                    line.setStrokeWidth(0.7f); line.setColor(accent()); cv.drawPath(path, line);
                }
                sign(getContext(), cv, p, k.kind, cx, cy + (up ? -0.4f : 0.4f), k.w * 0.62f, ink); break;
            }
            case UP: // the whole ring first, then its four quarters
                p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(m.ringFill); cv.drawOval(r, p);
                line.setStrokeWidth(0.3f); line.setColor(AppPack.luminance(m.ringFill) > 0.4 ? 0x26000000 : 0x2EFFFFFF); cv.drawOval(r, line);
                quarter(cv, m, k, 225); break;
            case DOWN: quarter(cv, m, k, 45); break;
            case LEFT: quarter(cv, m, k, 135); break;
            case RIGHT: quarter(cv, m, k, 315); break;
            case OK:
                fill(cv, k, AppPack.luminance(m.ringFill) > 0.4 && AppPack.luminance(m.body) < 0.4 ? m.body : AppPack.mix(m.ringFill, 0xFFFFFFFF, 0.10), k.w / 2);
                sign(getContext(), cv, p, k.kind, cx, cy, k.w * 0.42f, ink); break;
            default: break;
        }
    }

    private void quarter(Canvas cv, DeviceBook.Remote m, DeviceBook.Key k, int from) {
        boolean on = k.kind.name.equals(lit); float cx = k.x + k.w / 2, cy = k.y + k.h / 2, out = k.w / 2, in = out * 0.47f;
        if (on || tried.contains(k.kind.name)) {
            path.reset(); r.set(cx - out + 0.4f, cy - out + 0.4f, cx + out - 0.4f, cy + out - 0.4f); path.arcTo(r, from + 3, 84); r.set(cx - in, cy - in, cx + in, cy + in); path.arcTo(r, from + 85, -80); path.close();
            if (on) { p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(accent()); cv.drawPath(path, p); } else { line.setStrokeWidth(0.7f); line.setColor(accent()); cv.drawPath(path, line); }
        }
        double a = Math.toRadians(from + 45); float mid = out * 0.76f;
        p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(on ? onAccent() : AppPack.luminance(m.ringFill) > 0.4 ? 0x99202226 : 0xB3FFFFFF); cv.drawCircle(cx + (float) Math.cos(a) * mid, cy + (float) Math.sin(a) * mid, 0.75f, p);
    }

    /** A key's sign on its own, for the page beside the picture; and a device's shape ("form-tv"). */
    static final class Sign extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private DeviceBook.KeyKind kind; private String glyph, dot; private int ink = 0xFFFFFFFF, ground; private float part = 0.5f;
        Sign(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        void set(DeviceBook.KeyKind k, int ink, int ground) { kind = k; glyph = null; this.ink = ink; this.ground = ground; part = 0.5f; dot = k.help.equals("move") ? k.name : null; invalidate(); }
        void set(String glyph, int ink) { kind = null; dot = null; this.glyph = glyph; this.ink = ink; ground = 0; part = 1f; invalidate(); }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), d = Math.min(w, h);
            if (ground != 0) { p.setStyle(Paint.Style.FILL); p.setColor(kind != null && kind.fill != 0 ? kind.fill : ground); cv.drawCircle(w / 2, h / 2, d / 2, p); }
            if (glyph != null) { p.setColor(ink); cv.save(); cv.translate(w / 2 - d / 2, h / 2 - d / 2); cv.scale(d / 24f, d / 24f); cv.drawPath(RemoteArt.glyph(glyph), p); cv.restore(); }
            else if (dot != null) { p.setColor(ink); cv.save(); cv.rotate(dot.equals("up") ? 0 : dot.equals("right") ? 90 : dot.equals("down") ? 180 : 270, w / 2, h / 2); Path a = new Path(); float q = d * 0.2f; a.moveTo(w / 2, h / 2 - q); a.lineTo(w / 2 + q * 1.1f, h / 2 + q * 0.8f); a.lineTo(w / 2 - q * 1.1f, h / 2 + q * 0.8f); a.close(); cv.drawPath(a, p); cv.restore(); }
            else if (kind != null) sign(getContext(), cv, p, kind, w / 2, h / 2, d * part, ink);
        }
    }
}
