package tv.clean.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** App tile: rounded banner that lifts on focus (scale + elevation shadow) with a specular
 *  shine sweeping across once, like tvOS. The label lives outside (dock tooltip / grid caption). */
final class Tile extends FrameLayout {
    final ImageView image;
    final Shine shine;
    final View ring;
    final View glow; // soft light in the banner's own colour that blooms under the focused tile
    final View dot; // "running" indicator under dock tiles
    final float w, h, radius;
    final Home.App app;
    float scale = 1f;

    Tile(Context c, Home.App app, float w, float h) { this(c, app, w, h, Ui.dp(c, Ui.R_SMALL)); }

    Tile(Context c, Home.App app, float w, float h, float radiusPx) {
        super(c);
        this.app = app; this.w = w; this.h = h; this.radius = radiusPx;
        setContentDescription(app.label);
        setClipChildren(false); setClipToPadding(false);
        glow = new View(c);
        glow.setAlpha(0f);
        int gc = GlassDrawable.skin == GlassDrawable.FLAT2013 ? 0xFF3D8EF0 : app.banner == null ? 0xFF5A8CFF : Ui.average(app.banner); // 2013 focus: a blue glow
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        gd.setGradientRadius(h * 0.98f); // fits the glow view's half-height so no hard edge shows
        gd.setColors(new int[]{(gc & 0x00FFFFFF) | 0x99000000, gc & 0x00FFFFFF});
        glow.setBackground(gd);
        LayoutParams gl = new LayoutParams((int) (w * 1.8f), (int) (h * 2.0f));
        gl.leftMargin = (int) (-w * 0.4f); gl.topMargin = (int) (-h * 0.5f);
        addView(glow, gl);
        image = new ImageView(c);
        boolean tall = h > w * 0.6f; // Classic ribbon tiles: the whole logo on its own colour, never cropped
        image.setScaleType(tall ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        image.setImageDrawable(app.banner);
        if (app.module != null) image.setAlpha(0.6f); // not installed yet: dimmed until OK installs it
        image.setBackgroundColor(app.icon ? 0 : tall && app.banner != null ? (Ui.average(app.banner) | 0xFF000000) : 0xFF2C2C2E);
        if (app.icon) image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Ui.clip(image, radius);
        addView(image, new LayoutParams((int) w, (int) h));
        if (GlassDrawable.skin == GlassDrawable.FLAT2013) { // 2013: a glass gloss over the top half of every tile
            View gloss = new View(c);
            android.graphics.drawable.GradientDrawable gg = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x40FFFFFF, 0x0AFFFFFF});
            gloss.setBackground(gg); Ui.clip(gloss, radius);
            addView(gloss, new LayoutParams((int) w, (int) (h * 0.5f)));
        }
        shine = new Shine(c);
        Ui.clip(shine, radius);
        addView(shine, new LayoutParams((int) w, (int) h));
        ring = new View(c);
        ring.setAlpha(0f);
        addView(ring, new LayoutParams((int) w, (int) h));
        dot = new View(c);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL); d.setColor(0xCCFFFFFF);
        dot.setBackground(d); dot.setAlpha(0);
        int ds = (int) Ui.dp(c, 5);
        LayoutParams dl = new LayoutParams(ds, ds); dl.leftMargin = (int) (w - ds) / 2; dl.topMargin = (int) (h + Ui.dp(c, 9));
        addView(dot, dl);
        setPivotX(w / 2); setPivotY(h);
    }

    /** Scale relative to the bottom edge (dock magnification grows upward). */
    void lift(float s, boolean focused, int ms) {
        scale = s;
        if (Cfg.lite(getContext())) { // no animators, no elevation shadow, no glow or shine: just the ring
            animate().cancel(); setScaleX(s); setScaleY(s); setTranslationZ(0);
            glow.setAlpha(0f);
            if (focused && ring.getBackground() == null) ring.setBackground(Ui.focusFrame(getContext(), radius));
            ring.setAlpha(focused ? 1f : 0f);
            return;
        }
        long d = Ui.dur(getContext(), ms);
        animate().scaleX(s).scaleY(s).translationZ(focused ? Ui.dp(getContext(), 18) : 0)
                .setDuration(d).setInterpolator(Ui.out()).start();
        glow.animate().alpha(focused ? 1f : 0f).setDuration(d).setInterpolator(Ui.out()).start();
        if (focused) {
            boolean hc = Ui.highContrast(getContext()); // rebuilt only when the high-contrast setting flips
            if (ring.getBackground() == null || !Boolean.valueOf(hc).equals(ring.getTag())) { ring.setBackground(Ui.focusFrame(getContext(), radius)); ring.setTag(hc); }
            ring.animate().alpha(1f).setDuration(d).setInterpolator(Ui.out()).start();
        } else {
            ring.animate().alpha(0f).setDuration(d).setInterpolator(Ui.out()).start();
        }
        if (focused && d > 0) shine.sweep();
        if (GlassDrawable.skin == GlassDrawable.MATERIAL && !app.icon) morph(focused, d);
    }

    /** M3 Expressive shape morph: the focused tile rounds toward a pill, and settles back when focus leaves. */
    float corner = -1; android.animation.ValueAnimator morphAnim;
    void morph(boolean focused, long d) {
        float from = corner < 0 ? radius : corner, to = focused ? Math.min(h / 2f, radius * 2.2f) : radius;
        if (from == to) return;
        if (morphAnim != null) morphAnim.cancel();
        if (d <= 0) { setCorner(to); return; }
        morphAnim = android.animation.ValueAnimator.ofFloat(from, to);
        morphAnim.setDuration(d + 120); morphAnim.setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)); // expressive spring
        morphAnim.addUpdateListener(a -> setCorner((float) a.getAnimatedValue()));
        morphAnim.start();
    }
    void setCorner(float r) {
        corner = r;
        Ui.clip(image, r); Ui.clip(shine, r);
        if (ring.getBackground() instanceof android.graphics.drawable.GradientDrawable) ((android.graphics.drawable.GradientDrawable) ring.getBackground()).setCornerRadius(r);
    }

    void running(boolean on) { dot.animate().alpha(on ? 1 : 0).setDuration(Ui.fade(dot.getContext(), Ui.FAST)).start(); }

    /** A diagonal band of light that crosses the tile once. */
    static final class Shine extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final android.graphics.Matrix m = new android.graphics.Matrix();
        LinearGradient band; float bandW = -1;
        float t = -1;
        Shine(Context c) { super(c); setWillNotDraw(false); }

        void sweep() {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
            a.setDuration(650); a.setInterpolator(Ui.out());
            a.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { t = -1; invalidate(); }
            });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            if (t < 0) return;
            float w = getWidth(), x = -w * 0.6f + t * w * 2.2f;
            if (band == null || bandW != w) { // built once per size, then only moved
                band = new LinearGradient(0, 0, w * 0.35f, getHeight(), new int[]{0x00FFFFFF, 0x40FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
                bandW = w; p.setShader(band);
            }
            m.setTranslate(x, 0); band.setLocalMatrix(m);
            c.drawRect(0, 0, w, getHeight(), p);
        }
    }

    static Drawable iconBanner(Context c, Drawable icon, String label) {
        Bitmap bm = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        int avg = icon == null ? 0xFF2C2C2E : Ui.average(icon);
        cv.drawColor(blend(avg, 0xFF1C1C1E, 0.65f));
        if (icon != null) { icon.setBounds(124, 38, 196, 110); icon.draw(cv); }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xE6FFFFFF); tp.setTextSize(22); tp.setTypeface(Ui.font(c, 500)); tp.setTextAlign(Paint.Align.CENTER);
        String l = label.length() > 22 ? label.substring(0, 21) + "…" : label;
        cv.drawText(l, 160, 146, tp);
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
    }

    /** Mac look: the app's icon as a macOS app icon, a rounded square in the icon's own colour with the
     *  icon centred on it (TV icons come in every shape; this gives the Dock and Launchpad one shape). */
    static Drawable macIcon(Context c, Drawable icon) { return macIcon(c, icon, 0.225f); }

    /** As macIcon, with the look's corner radius (Ringkas squircles are rounder). */
    static Drawable macIcon(Context c, Drawable icon, float radius) {
        int S = 192; float pad = S * 0.06f, r = S * radius;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        int avg = icon == null ? 0xFF3A3A3C : Ui.average(icon);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, pad, 0, S - pad, blend(avg, 0xFFFFFFFF, 0.18f), blend(avg, 0xFF000000, 0.25f), Shader.TileMode.CLAMP));
        RectF sq = new RectF(pad, pad, S - pad, S - pad);
        cv.drawRoundRect(sq, r, r, bg);
        if (icon != null) {
            // full-bleed icons (opaque to the corners) fill the whole shape; round or small ones sit on the tinted square
            Bitmap probe = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, S, S); icon.draw(new Canvas(probe));
            boolean full = Color.alpha(probe.getPixel((int) (S * 0.12f), (int) (S * 0.12f))) > 200 && Color.alpha(probe.getPixel(S / 2, (int) (S * 0.03f))) > 200;
            probe.recycle();
            int in = full ? (int) pad : (int) (S * 0.17f);
            int w = icon.getIntrinsicWidth(), h = icon.getIntrinsicHeight();
            int box = S - 2 * in, iw = box, ih = box;
            if (!full && w > 0 && h > 0 && w != h) { if (w > h) ih = box * h / w; else iw = box * w / h; } // wide banners-as-icons keep their shape
            int l = (S - iw) / 2, t = (S - ih) / 2;
            icon.setBounds(l, t, l + iw, t + ih);
            cv.save(); Path clip = new Path(); clip.addRoundRect(sq, r, r, Path.Direction.CW); cv.clipPath(clip);
            icon.draw(cv); cv.restore();
        }
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(2); rim.setColor(0x33FFFFFF);
        cv.drawRoundRect(sq, r, r, rim);
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
    }

    /** Clean's dock: the app's icon filling a square to its edges; a round or small icon sits on its own colour. */
    static Drawable square(Context c, Drawable icon) {
        int S = 168;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        if (icon == null) { cv.drawColor(0xFF3A3A3C); return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm); }
        if (android.os.Build.VERSION.SDK_INT >= 26 && icon instanceof android.graphics.drawable.AdaptiveIconDrawable) { // both layers, without the launcher's mask
            android.graphics.drawable.AdaptiveIconDrawable a = (android.graphics.drawable.AdaptiveIconDrawable) icon;
            for (Drawable l : new Drawable[]{a.getBackground(), a.getForeground()}) if (l != null) { int o = S / 5; l.setBounds(-o, -o, S + o, S + o); l.draw(cv); }
            return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
        }
        icon.setBounds(0, 0, S, S); icon.draw(cv);
        boolean full = Color.alpha(bm.getPixel(S / 12, S / 12)) > 200 && Color.alpha(bm.getPixel(S - S / 12, S - S / 12)) > 200;
        if (!full) {
            bm.eraseColor(0); int avg = Ui.average(icon) | 0xFF000000;
            cv.drawColor(blend(avg, Ui.luminance(avg) > 0.6 ? 0xFFFFFFFF : 0xFF1C1C1E, 0.55f));
            int w = icon.getIntrinsicWidth(), h = icon.getIntrinsicHeight(), box = Math.round(S * 0.72f), iw = box, ih = box;
            if (w > 0 && h > 0 && w != h) { if (w > h) ih = box * h / w; else iw = box * w / h; }
            icon.setBounds((S - iw) / 2, (S - ih) / 2, (S + iw) / 2, (S + ih) / 2); icon.draw(cv);
        }
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
    }

    /** Classic 2013 menu tile for apps without a banner: a vivid gradient in the icon's colour with the icon centred. */
    static Drawable classicBanner(Context c, Drawable icon) {
        Bitmap bm = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        int avg = icon == null ? 0xFF6E7781 : Ui.average(icon);
        float[] hsv = new float[3]; Color.colorToHSV(avg, hsv); hsv[1] = Math.max(hsv[1], 0.55f); hsv[2] = Math.max(hsv[2], 0.75f);
        int vivid = Color.HSVToColor(hsv);
        Paint bg = new Paint(); bg.setShader(new LinearGradient(0, 0, 0, 180, blend(vivid, 0xFFFFFFFF, 0.15f), blend(vivid, 0xFF000000, 0.35f), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, 320, 180, bg);
        if (icon != null) { icon.setBounds(110, 40, 210, 140); icon.draw(cv); }
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
    }

    static int blend(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) * (1 - t) + Color.red(b) * t), (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
