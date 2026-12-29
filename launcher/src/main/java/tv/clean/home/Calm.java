package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Calm mode, the quiet screensaver: a dim clock over a faint glow in the colour of the hour, nothing else. It draws once
 *  a minute, each time in a slightly other place, so it costs a light stick nothing and never burns in. */
final class Calm extends FrameLayout {
    /** How long Home stays untouched before calm mode opens there by itself. */
    static final long AFTER_MS = 5 * 60_000L;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
    /** Picked instead of the theme's own screensaver. */
    static boolean chosen(Context c) { return "calm".equals(prefs(c).getString("dream_style", "theme")); }
    static boolean on(Context c) { return chosen(c) && prefs(c).getBoolean("dream_enabled", true); }

    /** Night, dawn, day, evening: the glow behind the clock. */
    private static int glow(int hour) { return hour < 5 || hour >= 20 ? 0xFF2A3566 : hour < 9 ? 0xFF7A4A52 : hour < 16 ? 0xFF2F5A6B : 0xFF7A4A2E; }

    private final LinearLayout in;
    private final TextView clock, date, next;
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random where = new Random();

    private final Runnable minute = new Runnable() {
        @Override public void run() {
            long fade = Ui.fade(getContext(), 1200);
            if (fade == 0 || in.getAlpha() == 0) show();
            else in.animate().alpha(0).setDuration(fade).withEndAction(Calm.this::show).start();
            postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000 + 50);
        }
    };

    Calm(Context c) {
        super(c);
        setBackgroundColor(Color.BLACK); setWillNotDraw(false);
        in = new LinearLayout(c); in.setOrientation(LinearLayout.VERTICAL); in.setGravity(Gravity.CENTER_HORIZONTAL); in.setAlpha(0);
        clock = Ui.text(c, 96 * Acct.clockScale(c), 200, 0xB8FFFFFF); clock.setEllipsize(null);
        date = Ui.text(c, 18, 400, 0x8CFFFFFF); next = Ui.text(c, 15, 400, 0x66FFFFFF);
        in.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(-2, -2); a.topMargin = (int) Ui.dp(c, 10); in.addView(date, a);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(-2, -2); b.topMargin = (int) Ui.dp(c, 8); in.addView(next, b);
        addView(in, new LayoutParams(-2, -2, Gravity.CENTER));
    }

    private void show() {
        Context c = getContext();
        Locale loc = Locale.forLanguageTag(TvViewer.get(c).getLanguage()); TimeZone tz = Prayer.tz(c); Date now = new Date();
        clock.setText(format(Acct.clockPattern(c, false), loc, tz, now));
        date.setText(format("EEEE, d MMMM", loc, tz, now));
        Object[] n = Prayer.next(c);
        next.setText(n == null ? "" : Prayer.label(c, n[0]) + "  " + format(Acct.hm(c), loc, tz, new Date((Long) n[1])));
        next.setVisibility(n == null ? GONE : VISIBLE);
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        in.setTranslationX((where.nextFloat() - 0.5f) * 0.24f * w); in.setTranslationY((where.nextFloat() - 0.5f) * 0.3f * h);
        int colour = glow(Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY));
        light.setShader(new RadialGradient(w / 2f + in.getTranslationX(), h / 2f + in.getTranslationY(), w * 0.5f,
                new int[]{Ui.a(0x59, colour), Ui.a(0x1F, colour), 0x00000000}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        invalidate();
        in.animate().alpha(1).setDuration(Ui.fade(c, 1200)).withEndAction(null).start();
    }

    private static String format(String pattern, Locale loc, TimeZone tz, Date at) { SimpleDateFormat f = new SimpleDateFormat(pattern, loc); f.setTimeZone(tz); return f.format(at); }

    @Override protected void onDraw(Canvas c) { if (light.getShader() != null) c.drawRect(0, 0, getWidth(), getHeight(), light); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); minute.run(); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(minute); in.animate().cancel(); super.onDetachedFromWindow(); }

    /** Calm mode over Home: any button leaves it, only the volume keeps working. */
    static final class Page extends FrameLayout implements Sheet {
        private final Home h;
        private boolean down; // the OK that opened this page is released here: only a press that began here counts
        Page(Home h) { super(h); this.h = h; addView(new Calm(h), new LayoutParams(-1, -1)); setClickable(true); setOnClickListener(v -> h.closeSheet()); }
        @Override public boolean key(KeyEvent e) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) down = true;
            else if (e.getAction() == KeyEvent.ACTION_UP && down) h.closeSheet();
            return true;
        }
        @Override public void onClose() {}
        @Override public boolean stays() { return false; }
    }
}
