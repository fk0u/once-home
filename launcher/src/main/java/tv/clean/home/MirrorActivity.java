package tv.clean.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.PixelCopy;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** A paired phone's screen: upright it stands on the TV as a phone, on its side it takes the whole screen. Asks first when this
 *  phone is new here. Back, Home and standby all end it. */
public class MirrorActivity extends Activity implements MirrorSession.Screen, SurfaceHolder.Callback {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MirrorSession session;
    private String lang;
    private boolean live, zoom, still, rested, covered = true;
    private float ratio;
    private float pan; // 0: the top of a zoomed phone, 1: its bottom
    private FrameLayout root;
    private SurfaceView picture;
    private Phone phone;
    private Glow glow;
    private LinearLayout words;
    private TextView head, sub, keys, pill;
    private View buttons;
    private ProgressBar busy;
    private WifiManager.WifiLock wifi;
    private Bitmap tiny;
    private final Runnable hide = () -> { fade(words, 0); fade(pill, 0); };

    static Intent intent(Context c) { return new Intent(c, MirrorActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (TvGuard.blockIfNotTv(this)) return;
        session = MirrorSession.now();
        if (session == null) { finish(); return; }
        lang = TvViewer.get(this).getLanguage(); still = Cfg.lite(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        build();
        setContentView(root);
        session.screen(this);
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { if (r - l != or - ol || bt - t != ob - ot) ui.post(this::place); });
        if (session.stage == MirrorSession.ASKING) question(); else open();
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) { // a Wi-Fi chip that naps between packets adds up to a tenth of a second
            wifi = wm.createWifiLock(Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "once:mirror");
            wifi.setReferenceCounted(false); wifi.acquire();
        }
    }

    /** Asked again while this screen was still saying that the last time is over. */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); MirrorSession m = MirrorSession.now(); if (m != null && m != session) recreate(); }

    private int px(float dp) { return Math.round(Ui.dp(this, dp)); }
    private String t(String key, Object... a) { return I18n.get(lang, key, a); }

    private void build() {
        root = new FrameLayout(this); Ui.mirror(root);
        if (root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) root.setTextDirection(View.TEXT_DIRECTION_RTL); // "OK: …" and a phone's name in Latin letters start at the right too
        glow = new Glow(Ui.ACCENT); root.setBackground(glow);
        picture = new SurfaceView(this); picture.setVisibility(View.INVISIBLE); picture.getHolder().addCallback(this);
        root.addView(picture, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
        phone = new Phone(this); root.addView(phone, new FrameLayout.LayoutParams(-1, -1));
        busy = new ProgressBar(this); busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xCCFFFFFF)); busy.setVisibility(View.GONE);
        root.addView(busy, new FrameLayout.LayoutParams(px(40), px(40), Gravity.CENTER));
        words = new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL);
        TextView eb = Ui.text(this, Ui.CAPTION, 700, Ui.TEXT_2); eb.setLetterSpacing(0.12f); eb.setText(t("mirror.title").toUpperCase(java.util.Locale.forLanguageTag(lang))); words.addView(eb);
        head = Ui.text(this, Ui.HEADLINE, 700, Ui.TEXT); lines(head, 4); head.setText(session.phone); words.addView(head, under(10));
        sub = Ui.text(this, Ui.BODY, 500, Ui.TEXT_2); lines(sub, 6); sub.setLineSpacing(0, 1.18f); sub.setText(t("mirror.safe")); words.addView(sub, under(10));
        keys = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT_2); lines(keys, 3); keys.setLineSpacing(0, 1.18f); keys.setText(t("tv.mirror_keys")); words.addView(keys, under(18));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(272), -2, Gravity.START | Gravity.CENTER_VERTICAL); lp.setMarginStart(px(Ui.SAFE_SIDE)); root.addView(words, lp);
        pill = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT); pill.setBackground(new GlassDrawable(Ui.dp(this, 16), 0xB3000000, Ui.dp(this, 1))); pill.setPadding(px(14), px(7), px(14), px(7)); pill.setAlpha(0);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); pl.bottomMargin = px(Ui.SAFE_TOP); root.addView(pill, pl);
        if (!still) { phone.setTranslationY(px(60)); phone.setAlpha(0); phone.animate().translationY(0).alpha(1).setDuration(420).setInterpolator(new DecelerateInterpolator(1.6f)).start(); }
    }

    private static void lines(TextView t, int max) { t.setSingleLine(false); t.setMaxLines(max); }
    private LinearLayout.LayoutParams under(int dp) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = px(dp); return l; }

    // ---- the first time

    private void question() {
        head.setText(t("tv.mirror_ask", session.phone)); sub.setText(t("tv.mirror_ask_sub")); keys.setVisibility(View.GONE);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        View yes = button(t("tv.pair_allow"), () -> { head.setText(session.phone); sub.setText(t("mirror.safe")); keys.setVisibility(View.VISIBLE); words.removeView(buttons); session.allow(); open(); });
        box.addView(yes, under(0)); box.addView(button(t("tv.pair_deny"), () -> { session.refuse(); finish(); }), under(8));
        buttons = box; words.addView(box, under(20));
        yes.requestFocus();
    }

    private TextView button(String label, Runnable then) {
        TextView b = Ui.text(this, Ui.BODY, 600, Ui.TEXT);
        Look.Face face = Look.face(this, Ui.dp(this, 18)).base(0x24FFFFFF);
        b.setText(label); b.setGravity(Gravity.CENTER); b.setPadding(px(16), px(11), px(16), px(11)); b.setBackground(face); b.setFocusable(true); b.setClickable(true);
        b.setOnFocusChangeListener((v, f) -> { face.set(f, false); b.setTextColor(Look.ink(this, f, false)); });
        b.setOnClickListener(v -> then.run());
        return b;
    }

    /** Allowed: a surface for the picture right away, so that the phone can start. It gets its size once the phone drawn around it has
     *  come to a rest (a surface can't move along on old Android). */
    private void open() {
        busy.setVisibility(View.VISIBLE); picture.setVisibility(View.VISIBLE);
        ui.postDelayed(() -> { rested = true; place(); }, still ? 0 : 430);
    }

    @Override public void surfaceCreated(SurfaceHolder h) { session.player.surface(h.getSurface()); session.begin(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {}
    @Override public void surfaceDestroyed(SurfaceHolder h) { session.player.surface(null); }

    // ---- the picture

    @Override public void shape(int w, int h) {
        boolean same = live && Math.abs(ratio - w / (float) h) < 0.03f * ratio; // only finer or softer: what is there can stay until the first of the new ones
        live = true; ratio = w / (float) h;
        if (same) { place(); return; }
        zoom = false; pan = 0; covered = true;
        phone.cover(1); busy.setVisibility(View.VISIBLE);
        place();
    }

    @Override public void first() {
        if (!covered) return;
        covered = false; busy.setVisibility(View.GONE);
        if (still) phone.cover(0); else { ValueAnimator a = ValueAnimator.ofFloat(1, 0); a.setDuration(280); a.addUpdateListener(x -> phone.cover((float) x.getAnimatedValue())); a.start(); }
        root.setContentDescription(session.phone);
        ((AudioManager) getSystemService(AUDIO_SERVICE)).requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); // music in the background makes room
        peek();
        ui.removeCallbacks(sample); ui.postDelayed(sample, 300);
    }

    private boolean upright() { return session.h > session.w || !live; }

    /** Where the picture goes: upright with room for the phone's edge, on its side as large as the TV; zoomed, twice that or without its bars. */
    private void place() {
        int W = root.getWidth(), H = root.getHeight();
        if (W == 0 || H == 0) return;
        boolean up = upright();
        int pw = up ? Math.min(session.w, session.h) : session.w, ph = up ? Math.max(session.w, session.h) : session.h;
        if (up && pw == ph) { pw = 9; ph = 20; }
        float k = up ? Math.min(H * 0.88f / ph, W * 0.4f / pw) : Math.min(W / (float) pw, H / (float) ph);
        if (zoom) k = up ? Math.min(k * 2.2f, W * 0.62f / pw) : Math.max(W / (float) pw, H / (float) ph);
        int w = Math.round(pw * k), h = Math.round(ph * k), edge = Math.round(H * 0.06f);
        int x = (W - w) / 2, y = h + 2 * edge <= H || !up ? (H - h) / 2 : Math.round(edge - (h + 2 * edge - H) * pan);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) picture.getLayoutParams();
        if (rested && (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y)) { lp.width = w; lp.height = h; lp.leftMargin = x; lp.topMargin = y; picture.setLayoutParams(lp); }
        phone.at(x, y, w, h, up);
        boolean room = up && !zoom;
        words.setVisibility(room ? View.VISIBLE : View.GONE); pill.setVisibility(room ? View.GONE : View.VISIBLE);
    }

    /** Whose screen this is and which keys there are, for a few seconds. */
    private void peek() {
        pill.setText(zoom && upright() ? t("tv.mirror_keys_zoom") : session.phone + "  ·  " + t("tv.mirror_keys"));
        fade(words, 1); fade(pill, 1);
        ui.removeCallbacks(hide); ui.postDelayed(hide, 5000);
    }

    private void fade(View v, float to) { if (still) v.setAlpha(to); else v.animate().alpha(to).setDuration(260).start(); }

    @Override public void over() {
        live = false;
        ui.removeCallbacks(sample); ui.removeCallbacks(hide);
        boolean lost = session.why.equals("lost");
        if (!lost && !session.why.equals("tv_codec") || isFinishing()) { finish(); return; }
        phone.cover(1); busy.setVisibility(View.GONE); zoom = false; place();
        if (buttons != null) words.removeView(buttons);
        head.setText(t(lost ? "tv.mirror_lost" : "tv.mirror_codec")); sub.setText(""); keys.setText("");
        words.animate().cancel(); words.setVisibility(View.VISIBLE); words.setAlpha(1);
        ui.postDelayed(this::finish, 3000);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (!live) return super.onKeyDown(code, e);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_A:
                if (e.getRepeatCount() == 0) { zoom = !zoom; pan = 0; place(); peek(); } return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (zoom && upright()) { pan = Math.max(0, Math.min(1, pan + (code == KeyEvent.KEYCODE_DPAD_UP ? -0.2f : 0.2f))); place(); } else peek(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MENU: case KeyEvent.KEYCODE_INFO: peek(); return true;
            case KeyEvent.KEYCODE_MEDIA_STOP: finish(); return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations()) finish(); }

    @Override public void finish() {
        if (session != null) { if (session.stage == MirrorSession.ASKING) session.refuse(); else session.end("tv_stopped"); }
        super.finish();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (session != null) { session.screen(null); session.end("tv_stopped"); }
        if (wifi != null && wifi.isHeld()) wifi.release();
        ((AudioManager) getSystemService(AUDIO_SERVICE)).abandonAudioFocus(null);
        super.onDestroy();
    }

    // ---- the light around it

    /** Every second and a half the colours at both sides of the picture, from a copy of 16 × 16 points. */
    private final Runnable sample = new Runnable() {
        @Override public void run() {
            if (!live || still || Build.VERSION.SDK_INT < 24 || !picture.getHolder().getSurface().isValid()) return;
            if (tiny == null) tiny = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
            try { PixelCopy.request(picture, tiny, r -> { if (r == PixelCopy.SUCCESS && live) glow.to(side(0), side(8)); }, ui); } catch (IllegalArgumentException ignored) {} // the surface has just gone
            ui.postDelayed(this, 1500);
        }
    };

    /** The colour of one half, the vivid points counting most, never bright enough to dazzle in a dark room. */
    private int side(int from) {
        int[] p = new int[8 * 16]; tiny.getPixels(p, 0, 8, from, 0, 8, 16);
        float r = 0, g = 0, b = 0, all = 0;
        for (int c : p) {
            int cr = Color.red(c), cg = Color.green(c), cb = Color.blue(c);
            float n = 8 + Math.max(cr, Math.max(cg, cb)) - Math.min(cr, Math.min(cg, cb));
            r += cr * n; g += cg * n; b += cb * n; all += n;
        }
        float[] hsv = new float[3]; Color.RGBToHSV(Math.round(r / all), Math.round(g / all), Math.round(b / all), hsv);
        hsv[1] = Math.min(1, hsv[1] * 1.35f); hsv[2] = Math.min(0.62f, hsv[2]);
        return Color.HSVToColor(hsv);
    }

    private static final class Glow extends Drawable {
        private final Paint p = new Paint(Paint.DITHER_FLAG);
        private int left, right;
        private ValueAnimator run;

        Glow(int accent) { left = right = Tile.blend(accent | 0xFF000000, 0xFF000000, 0.62f); }

        void to(int l, int r) {
            if (run != null) run.cancel();
            int l0 = left, r0 = right; long[] last = {0};
            if (near(l0, l) && near(r0, r)) return;
            run = ValueAnimator.ofFloat(0, 1); run.setDuration(900);
            run.addUpdateListener(a -> {
                if (a.getCurrentPlayTime() - last[0] < 60 && a.getAnimatedFraction() < 1) return; // 15 steps a second are smooth enough for light
                last[0] = a.getCurrentPlayTime(); float f = (float) a.getAnimatedValue();
                left = Tile.blend(l0, l, f) | 0xFF000000; right = Tile.blend(r0, r, f) | 0xFF000000; invalidateSelf();
            });
            run.start();
        }

        private static boolean near(int a, int b) { return Math.abs(Color.red(a) - Color.red(b)) + Math.abs(Color.green(a) - Color.green(b)) + Math.abs(Color.blue(a) - Color.blue(b)) < 12; }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            c.drawColor(0xFF08080B);
            if (b.isEmpty()) return; // no size yet: a gradient of radius 0 throws
            spot(c, b, 0.3f, left); spot(c, b, 0.7f, right);
        }

        private void spot(Canvas c, Rect b, float x, int color) {
            p.setShader(new RadialGradient(b.width() * x, b.exactCenterY(), b.width() * 0.44f, Ui.a(0x9E, color), Ui.a(0, color), Shader.TileMode.CLAMP));
            c.drawRect(b, p);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** The phone around an upright picture, and what covers the picture until it is there. The edge also hides the picture's square
     *  corners: what lies on a surface can't be clipped to a round shape. */
    private static final class Phone extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF in = new RectF(), out = new RectF();
        private final Path edge = new Path();
        private float cover = 1, r;
        private boolean up;

        Phone(Context c) { super(c); line.setStyle(Paint.Style.STROKE); }

        void at(int x, int y, int w, int h, boolean upright) {
            in.set(x, y, x + w, y + h); up = upright;
            r = up ? w * 0.075f : 0;
            float b = r * 0.45f;
            out.set(in); out.inset(-b, -b);
            edge.reset(); edge.setFillType(Path.FillType.EVEN_ODD);
            edge.addRoundRect(out, r + b, r + b, Path.Direction.CW); edge.addRoundRect(in, r, r, Path.Direction.CW);
            line.setStrokeWidth(Math.max(1, w * 0.004f));
            invalidate();
        }

        void cover(float a) { cover = a; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (cover > 0 && !in.isEmpty()) { p.setColor(Ui.a(Math.round(255 * cover), 0x050506)); c.drawRoundRect(in, r, r, p); }
            if (!up || in.isEmpty()) return;
            float b = in.left - out.left, h = in.height();
            p.setColor(0xFF2A2A2E); // the buttons on the side
            c.drawRoundRect(out.right - b * 0.2f, in.top + h * 0.2f, out.right + b * 0.28f, in.top + h * 0.3f, b * 0.2f, b * 0.2f, p);
            c.drawRoundRect(out.right - b * 0.2f, in.top + h * 0.34f, out.right + b * 0.28f, in.top + h * 0.4f, b * 0.2f, b * 0.2f, p);
            p.setColor(0xFF0C0C0E); c.drawPath(edge, p);
            line.setColor(0x66FFFFFF); c.drawRoundRect(out, r + b, r + b, line);
        }
    }
}
