package tv.clean.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The start-up animation, once per launcher process. Motion spec: docs/brand/once/motion.html#splash.
 *    0 –  900 ms  the ensō is painted in one brush stroke (ease drawer)
 *  700 – 1150 ms  the ember lights inside it (soft overshoot) and breathes once
 *  850 – 1300 ms  O N C E rise 18 px and fade in, 60 ms apart
 *  1750 ms        everything zooms 1 → 1.06 and fades (380 ms), revealing Home
 *  One custom View + four TextViews and property animators: no bitmaps, no blur, smooth on 1 GB sticks. */
final class Splash extends FrameLayout {
    static boolean shown;                    // once per process
    static volatile boolean active;          // keys are ignored while it plays
    private static final String NAME = "ONCE";
    private final float S;
    private final Enso mark;
    private final LinearLayout stack;
    private final TextView[] letters = new TextView[NAME.length()];
    private final Runnable onDone;
    private boolean ended;
    private ValueAnimator stroke, ember;
    private BrandFilm film;
    private final Runnable endTask = this::end;

    static void show(Home h, ViewGroup root, Runnable onDone) {
        if (shown) { onDone.run(); return; }
        shown = true; active = true;
        Splash s = new Splash(h, onDone);
        root.addView(s, new FrameLayout.LayoutParams(-1, -1));
        s.setOutlineProvider(null); s.setTranslationZ(10_000f); // stays above widgets and pages Home adds after it
        s.play(Ui.dur(h, 1000) > 0);
    }

    private Splash(Context c, Runnable onDone) {
        super(c);
        this.onDone = onDone;
        S = c.getResources().getDisplayMetrics().widthPixels / 1920f;
        setClickable(true); setFocusable(false);
        // the look's page colours (cocoa in the default look, the same evening room as the app icon)
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ui.BG_TOP, Ui.BG_BOTTOM, Ui.BG_BOTTOM});
        setBackground(bg);

        stack = new LinearLayout(c); stack.setOrientation(LinearLayout.VERTICAL); stack.setGravity(Gravity.CENTER_HORIZONTAL);
        mark = new Enso(c); mark.set(0f, 0f);
        stack.addView(mark, new LinearLayout.LayoutParams(px(230), px(230)));
        LinearLayout word = new LinearLayout(c); word.setGravity(Gravity.CENTER);
        for (int i = 0; i < NAME.length(); i++) {
            TextView t = new TextView(c); t.setText(String.valueOf(NAME.charAt(i)));
            t.setTextColor(Ui.TEXT); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px(76));
            t.setTypeface(Ui.font(c, 700)); t.setIncludeFontPadding(false); t.setPadding(px(10), 0, px(10), 0);
            t.setAlpha(0f); t.setTranslationY(px(18));
            letters[i] = t; word.addView(t);
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2); wl.topMargin = px(44);
        stack.addView(word, wl);
        addView(stack, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    private int px(float v) { return Math.round(v * S); }

    private void play(boolean motion) {
        if (motion && Ui.WARM && BrandFilm.capable(getContext())) { playFilm(); return; }
        playNative(motion);
    }

    /** Capable devices: the rendered film (motion/OnceSplash, same beats). The native views stay hidden underneath and
     *  take over if the film fails; a timeout guarantees the splash always ends. */
    private void playFilm() {
        stack.setVisibility(INVISIBLE);
        BrandFilm.trying(getContext(), true);
        film = new BrandFilm(getContext(), R.raw.once_splash, false, new BrandFilm.Listener() {
            public void onFirstFrame() { BrandFilm.trying(getContext(), false); removeCallbacks(stall); removeCallbacks(endTask); postDelayed(endTask, 2300); } // the film runs 1.77 s
            public void onEnd() { end(); }
            public void onFail() { fallBack(); }
        });
        addView(film, 0, new FrameLayout.LayoutParams(-1, -1));
        postDelayed(stall, 1200); // a slow decoder start: don't leave an empty card, paint it natively instead
    }

    private final Runnable stall = this::fallBack;
    private void fallBack() {
        if (ended || film == null) return;
        removeCallbacks(stall); removeCallbacks(endTask);
        BrandFilm.distrust();
        BrandFilm f = film; film = null; f.release(); removeView(f);
        stack.setVisibility(VISIBLE); playNative(true);
    }

    private void playNative(boolean motion) {
        if (!motion) { // reduced motion: the finished frame, held briefly
            mark.set(1f, 1f);
            for (TextView t : letters) { t.setAlpha(1f); t.setTranslationY(0f); }
            postDelayed(endTask, 700);
            return;
        }
        stroke = ValueAnimator.ofFloat(0f, 1f); stroke.setDuration(900); stroke.setInterpolator(Ui.drawer());
        stroke.addUpdateListener(a -> { mark.reveal = (float) a.getAnimatedValue(); mark.invalidate(); });
        stroke.start();
        ember = ValueAnimator.ofFloat(0f, 1f); ember.setDuration(1000); ember.setStartDelay(700);
        OvershootInterpolator pop = new OvershootInterpolator(1.4f);
        ember.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            mark.ember = pop.getInterpolation(Math.min(1f, f / 0.45f));   // lights in the first 450 ms
            mark.glow = (float) Math.sin(Math.PI * f);                   // then one slow breath
            mark.invalidate();
        });
        ember.start();
        for (int i = 0; i < letters.length; i++) {
            letters[i].animate().alpha(1f).translationY(0f).setStartDelay(850 + i * 60L).setDuration(450).setInterpolator(Ui.out()).start();
        }
        postDelayed(endTask, 1750);
    }

    private void end() {
        if (ended) return; ended = true; active = false;
        long d = Ui.dur(getContext(), 380); // Reduce motion: no zoom, an instant cut
        if (d > 0 && film != null) film.animate().scaleX(1.06f).scaleY(1.06f).setDuration(d).setInterpolator(Ui.out()).start();
        if (d > 0) stack.animate().scaleX(1.06f).scaleY(1.06f).setDuration(d).setInterpolator(Ui.out()).start();
        animate().alpha(0f).setDuration(d).setInterpolator(Ui.out()).withEndAction(() -> {
            ViewGroup p = (ViewGroup) getParent(); if (p != null) p.removeView(this); onDone.run();
        }).start();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(endTask); removeCallbacks(stall);
        if (stroke != null) stroke.cancel();
        if (ember != null) ember.cancel();
        stack.animate().cancel();
        if (film != null) { BrandFilm.trying(getContext(), false); film.animate().cancel(); film.release(); } // closed early is not stuck
        for (TextView t : letters) t.animate().cancel();
        end();
        animate().cancel();
        super.onDetachedFromWindow();
    }
}
