package tv.clean.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/** Screensaver (this DreamService) = macOS-style lock: photo slideshow, date, big clock, profile photo, "press OK".
 *  At boot the launcher shows Profiles ("Siapa yang menonton?") instead. */
public class Lock extends DreamService {
    LockView view;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!getSharedPreferences("home", MODE_PRIVATE).getBoolean("dream_enabled", true)) { finish(); return; } // turned off from the phone
        setInteractive(true); // OK unlocks; other keys just nudge the hint
        setFullscreen(true);
        setScreenBright(false); // low-energy: the system dims the panel while the screensaver runs
        if (Calm.chosen(this)) setContentView(new Calm(this));
        else if (Look.dot(this)) setContentView(new NothingHome.Clock(this)); // the Nothing look: its clock, on black
        else { view = new LockView(this); setContentView(view); }
        getSharedPreferences("home", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(offWatch);
    }

    /** Turned off from the phone while it is showing: leave at once instead of waiting for the next start. */
    final android.content.SharedPreferences.OnSharedPreferenceChangeListener offWatch = (p, k) -> {
        if ("dream_enabled".equals(k) && !p.getBoolean(k, true)) finish();
    };

    @Override public void onDetachedFromWindow() {
        getSharedPreferences("home", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(offWatch);
        super.onDetachedFromWindow();
    }

    @Override public void onDreamingStarted() { super.onDreamingStarted(); if (view != null) view.start(); }
    @Override public void onDreamingStopped() { if (view != null) view.stop(); super.onDreamingStopped(); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (view == null) { if (e.getAction() == KeyEvent.ACTION_UP) finish(); return e.getKeyCode() != KeyEvent.KEYCODE_HOME || super.dispatchKeyEvent(e); }
        if (isOk(e.getKeyCode())) {
            if (e.getAction() == KeyEvent.ACTION_UP) view.unlock(this::finish);
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_HOME) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) view.nudge();
        return true;
    }

    static boolean isOk(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_BUTTON_A; }

    /** Wallpaper/photo slideshow shared by the lock and the profile picker. */
    static class Backdrop extends FrameLayout {
        final Handler ui = new Handler(Looper.getMainLooper());
        final ImageView back, front;
        final List<String> walls = new ArrayList<>();
        int index;

        Backdrop(Context c, int[] scrim) {
            super(c);
            setBackgroundColor(Color.BLACK);
            back = Hero.img(c); front = Hero.img(c); front.setAlpha(0f);
            addView(back, new LayoutParams(-1, -1)); addView(front, new LayoutParams(-1, -1));
            View s = new View(c);
            s.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, scrim));
            addView(s, new LayoutParams(-1, -1));
            for (String sub : new String[]{"wallpapers", "photos"}) { // photos = sent from the phone (Google Photos via its picker)
                File dir = c.getExternalFilesDir(sub);
                String[] names = dir == null ? null : dir.list();
                if (names != null) { Arrays.sort(names); for (String n : names) if (n.matches("(?i).*\\.(jpe?g|png|webp)")) walls.add(new File(dir, n).getPath()); }
            }
            if (Hero.wallMode(c).equals("default") || Skin.on(c) != null && "theme".equals(Hero.wallPick(c))) walls.clear();
            index = c.getSharedPreferences("home", Context.MODE_PRIVATE).getInt("wp", 0);
        }

        long interval = 30_000; int fadeMs = 1500;

        final Runnable slide = () -> advanceSlide();

        void advanceSlide() {
            if (walls.isEmpty()) {
                back.setImageBitmap(Hero.defaultWall(getContext(), getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels));
                return;
            }
            displayPhoto(walls.get(index++ % walls.size()), back.getDrawable() != null);
            ui.postDelayed(slide, interval);
        }

        boolean stopped;

        void start() { stopped = false; ui.removeCallbacksAndMessages(null); advanceSlide(); }
        void stop() { stopped = true; ui.removeCallbacksAndMessages(null); front.animate().cancel(); }

        @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }

        void displayPhoto(String path, boolean fade) {
            Hero.decoder.execute(() -> {
                Bitmap bm = Pictures.forView(path, 1920, 1080);
                if (bm == null) return;
                ui.post(() -> {
                    if (stopped || !isAttachedToWindow()) return;
                    if (!fade) { back.setImageBitmap(bm); return; }
                    front.setImageBitmap(bm); front.setAlpha(0f);
                    front.animate().alpha(1).setDuration(fadeMs).withEndAction(() -> { back.setImageBitmap(bm); front.setAlpha(0f); front.setImageDrawable(null); }).start();
                });
            });
        }

        /** Slide away (macOS style), then run `done`. */
        void unlock(Runnable done) {
            stop();
            long d = Ui.dur(getContext(), Ui.SLOW);
            if (d <= 0) { done.run(); return; }
            animate().alpha(0).translationY(-getHeight() * 0.06f).setDuration(d)
                    .setInterpolator(Ui.out()).withEndAction(done).start();
        }
    }

    static class LockView extends Backdrop {
        final TextView date, clock, hint;

        LockView(Context c) {
            // Low-energy look: heavy scrim (dim photo), slow slideshow with long fades.
            super(c, new int[]{0xD9000000, 0x99000000, 0x99000000, 0xD9000000});
            interval = 120_000; fadeMs = (int) Ui.fade(c, 3000);
            float d = Ui.dp(c, 1);
            LinearLayout top = new LinearLayout(c); top.setOrientation(LinearLayout.VERTICAL); top.setGravity(Gravity.CENTER_HORIZONTAL);
            date = Ui.text(c, 22, 500, 0xE6FFFFFF); date.setGravity(Gravity.CENTER);
            clock = Ui.text(c, 112 * Acct.clockScale(c), 600, Color.WHITE);
            clock.setGravity(Gravity.CENTER); clock.setEllipsize(null); // full width + no ellipsis: "00.25" was cut to "00.2"
            date.setAlpha(0.7f); clock.setAlpha(0.8f); // low-energy: dimmer type
            top.addView(date, new LinearLayout.LayoutParams(-1, -2));
            top.addView(clock, new LinearLayout.LayoutParams(-1, -2));
            LayoutParams tl = new LayoutParams(-1, -2, Gravity.TOP); tl.topMargin = (int) (56 * d);
            addView(top, tl);

            LinearLayout user = new LinearLayout(c); user.setOrientation(LinearLayout.VERTICAL); user.setGravity(Gravity.CENTER_HORIZONTAL);
            String name = Cfg.s(c, "user_name", R.string.user_name);
            ImageView photo = Avatar.view(c, 84);
            GradientDrawable ring = new GradientDrawable(); ring.setShape(GradientDrawable.OVAL); ring.setStroke((int) (2 * d), 0xB3FFFFFF);
            photo.setForeground(ring);
            user.addView(photo);
            TextView who = Ui.text(c, 20, 600, Color.WHITE); who.setText(name.isEmpty() ? "ONCE" : name);
            who.setPadding(0, (int) (12 * d), 0, (int) (8 * d));
            user.addView(who, new LinearLayout.LayoutParams(-2, -2));
            hint = Ui.text(c, 14, 500, 0xE6FFFFFF);
            hint.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(c).getLanguage(), "tv.lock_unlock_hint"));
            hint.setPadding((int) (16 * d), (int) (7 * d), (int) (16 * d), (int) (7 * d));
            hint.setBackground(new GlassDrawable(16 * d, 0x33FFFFFF, d));
            user.addView(hint, new LinearLayout.LayoutParams(-2, -2));
            LayoutParams ul = new LayoutParams(-1, -2, Gravity.BOTTOM); ul.bottomMargin = (int) (52 * d);
            addView(user, ul);
        }

        final Runnable tick = new Runnable() { public void run() {
            tech.kousozo.tahoetv.core.Viewer tv = TvViewer.get(getContext());
            Locale loc = Locale.forLanguageTag(tv.getLanguage());
            TimeZone tz = TimeZone.getTimeZone(tv.getZone().getId());
            Date now = new Date();
            SimpleDateFormat tf = new SimpleDateFormat(Acct.clockPattern(getContext(), false), loc);
            tf.setTimeZone(tz);
            SimpleDateFormat df = new SimpleDateFormat("EEEE, d MMMM", loc);
            df.setTimeZone(tz);
            clock.setText(tf.format(now));
            date.setText(df.format(now));
            ui.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000 + 50);
        } };

        @Override void start() { super.start(); tick.run(); }

        void nudge() {
            hint.animate().cancel(); hint.setTranslationX(0);
            float n = Ui.dp(getContext(), 8);
            hint.animate().translationX(n).setDuration(60).withEndAction(() -> hint.animate().translationX(-n).setDuration(60)
                    .withEndAction(() -> hint.animate().translationX(0).setDuration(60).start()).start()).start();
        }

        static String initials(String name) {
            StringBuilder sb = new StringBuilder();
            for (String part : name.split("[\\s-]+")) if (!part.isEmpty() && sb.length() < 2) sb.append(Character.toUpperCase(part.charAt(0)));
            return sb.toString();
        }
    }

    /** Boot screen: "Siapa yang menonton?" with the owner profile (photo, last app), a guest profile and the kids profile. */
    static class Profiles extends Backdrop {
        interface Pick { void pick(String profile); }
        /** Warm taupe for the guest card: mid-tone so the white focus ring stays visible (LIGHT_SURFACE_HI was too close to white). */
        static final int GUEST_TILE = 0xFFB8A99C;
        static final String[] ALL = {"main", Kids.PROFILE, "guest"}; // the Figma order: me, kids, guest
        final String[] KEYS;
        final LinearLayout[] cards;

        /** Kids shows once it has been set up (a PIN), or when switched on in Settings → Profiles. */
        static boolean kidsOn(Context c) { return Cfg.p(c).getBoolean("profile_kids", Kids.hasPin(c)); }
        /** Guest is off until switched on in Settings → Profiles. */
        static boolean guestOn(Context c) { return Cfg.p(c).getBoolean("profile_guest", false); }
        /** "Who's watching?" at start-up: only when there is more than one profile, unless switched off. */
        static boolean pickerOn(Context c) { return (kidsOn(c) || guestOn(c)) && Cfg.p(c).getBoolean("profile_picker", true); }
        static String[] enabled(Context c) {
            java.util.List<String> l = new java.util.ArrayList<>(); l.add("main");
            if (kidsOn(c)) l.add(Kids.PROFILE);
            if (guestOn(c)) l.add("guest");
            return l.toArray(new String[0]);
        }
        /** The profile to open without asking: the last one if it is still on, else the main one. */
        static String startProfile(Context c, String current) {
            for (String k : enabled(c)) if (k.equals(current)) return current;
            return "main";
        }
        int sel = 0;
        boolean okDown;
        final Pick onPick;
        final float S;

        final int look; // each theme has its own picker
        private Portrait art; private TextView artLetters; // Classic: the chosen profile, large at the left

        Profiles(Context c, String lastApp, android.graphics.drawable.Drawable lastIcon, String current, Pick onPick) {
            super(c, Look.of(c) == Look.CLEAN ? new int[]{0x8C000000, 0x33000000, 0x33000000, 0xA6000000} : new int[]{0xB3000000, 0x8C000000, 0xB3000000});
            this.onPick = onPick; look = Look.of(c);
            if ("theme".equals(Hero.wallPick(c))) walls.clear(); // the same picture as the Home it opens
            S = c.getResources().getDisplayMetrics().widthPixels / 1920f;
            if (look == Look.FLOW || look == Look.CLASSIC) { View page = new View(c); page.setBackground(Look.page((Home) c)); addView(page, new LayoutParams(-1, -1)); } // a page of its own over the pictures
            String lang2 = TvViewer.get(c).getLanguage();
            String name = Cfg.s(c, "user_name", R.string.user_name);
            String me = name.isEmpty() ? tech.kousozo.tahoetv.core.I18n.get(lang2, "tv.lock_me") : name;
            java.util.List<String> keys = new java.util.ArrayList<>(java.util.Arrays.asList(enabled(c)));
            if (!keys.contains(current)) keys.add(current); // the profile in use always has its card
            KEYS = keys.toArray(new String[0]);
            cards = new LinearLayout[KEYS.length];
            String kidsLbl = tech.kousozo.tahoetv.core.I18n.get(lang2, "tv.lock_kids");
            for (int i = 0; i < KEYS.length; i++) {
                if (KEYS[i].equals(current)) sel = i;
                if ("main".equals(KEYS[i])) cards[i] = card(c, i, initials(me), Ui.ACCENT, me, null);
                else if (Kids.PROFILE.equals(KEYS[i])) cards[i] = card(c, i, kidsLbl.isEmpty() ? "A" : kidsLbl.substring(0, 1).toUpperCase(), tech.kousozo.tahoetv.core.Brand.PINE, kidsLbl,
                            tech.kousozo.tahoetv.core.I18n.get(lang2, Kids.hasPin(c) ? "tv.lock_pin_locked" : "tv.lock_kids_badge"));
                else cards[i] = card(c, i, "+", GUEST_TILE, tech.kousozo.tahoetv.core.I18n.get(lang2, "tv.lock_guest"), null);
                final int idx = i;
                cards[i].setClickable(true); cards[i].setFocusable(false); cards[i].setFocusableInTouchMode(false);
                cards[i].setOnClickListener(v -> { sel = idx; render(); onPick.pick(KEYS[idx]); });
            }
            String who = tech.kousozo.tahoetv.core.I18n.get(lang2, "tv.lock_who_title"), hint = tech.kousozo.tahoetv.core.I18n.get(lang2, "tv.pick_hint");
            if (look == Look.FLOW) flow(c, who, hint); else if (look == Look.CLEAN) clean(c, who); else if (look == Look.CLASSIC) classic(c, who); else tvos(c, who, hint);
            Ui.direction(this);
            render();
        }

        private LinearLayout column(Context c, int gravity) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(gravity); l.setClipChildren(false); return l; }
        private LinearLayout row(Context c, float gap) {
            LinearLayout row = new LinearLayout(c); row.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL); row.setClipChildren(false);
            for (int i = 0; i < cards.length; i++) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); if (i > 0) lp.setMarginStart(Math.round(gap * S)); row.addView(cards[i], lp); }
            return row;
        }
        private static LinearLayout.LayoutParams top(int w, float m) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2); lp.topMargin = Math.round(m); return lp; }

        /** tvOS: the question in the middle, the cards under it, over the wallpaper. */
        private void tvos(Context c, String who, String hint) {
            LinearLayout col = column(c, Gravity.CENTER_HORIZONTAL);
            TextView title = txt(c, who, 72, 700, Ui.TEXT);
            title.setLetterSpacing(-0.02f); title.setGravity(Gravity.CENTER);
            // a fixed wide box (wrapping to two lines if a language needs it): the column is only as wide as the three cards, which cut the title off
            title.setSingleLine(false); title.setMaxLines(2);
            col.addView(title, new LinearLayout.LayoutParams(Math.round(1500 * S), -2));
            col.addView(row(c, 56), top(-2, 118 * S));
            addView(col, new LayoutParams(-2, -2, Gravity.CENTER));
            LayoutParams hl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hl.bottomMargin = Math.round(130 * S);
            addView(txt(c, hint, 19, 500, 0x9EFFF6EC), hl);
        }

        /** Material Flow: a big question at the left, expressive portraits standing free at the right. */
        private void flow(Context c, String who, String hint) {
            LinearLayout left = column(c, Gravity.START);
            left.addView(time(c, 44, 600, Flow.LILAC));
            TextView title = txt(c, who, 96, 700, Flow.TEXT); title.setLetterSpacing(-0.03f); title.setSingleLine(false); title.setMaxLines(3); title.setLineSpacing(0, 1.02f);
            left.addView(title, top(-1, 28 * S));
            TextView h = txt(c, hint, 24, 500, Flow.TEXT2); h.setSingleLine(false); h.setMaxLines(2); left.addView(h, top(-1, 36 * S));
            boolean many = cards.length > 2;
            LayoutParams ll = new LayoutParams(Math.round((many ? 560 : 660) * S), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart(Math.round(120 * S)); addView(left, ll);
            LayoutParams rl = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.END); rl.setMarginEnd(Math.round(110 * S)); addView(row(c, 44), rl);
        }

        /** Clean: the large clock of its Home, and the profiles as small round photos under it. */
        private void clean(Context c, String who) {
            LinearLayout top = column(c, Gravity.CENTER_HORIZONTAL);
            TextView clock = time(c, 264, 300, Ui.TEXT); clock.setLetterSpacing(-0.05f); top.addView(clock, top(-2, 0));
            java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag(TvViewer.get(c).getLanguage())); df.setTimeZone(Prayer.tz(c));
            top.addView(txt(c, df.format(new Date()), 30, 500, 0xE6FFFFFF), top(-2, 12 * S));
            LayoutParams tl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); tl.topMargin = Math.round(150 * S); addView(top, tl);
            LinearLayout low = column(c, Gravity.CENTER_HORIZONTAL);
            low.addView(txt(c, who, 26, 500, 0xCCFFFFFF), top(-2, 0));
            low.addView(row(c, 60), top(-2, 40 * S));
            LayoutParams ll = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); ll.bottomMargin = Math.round(96 * S); addView(low, ll);
        }

        /** Classic: a list menu, the chosen profile large at the left. */
        private void classic(Context c, String who) {
            art = new Portrait(c, look, 0, Math.round(420 * S)); artLetters = txt(c, "", 150, 700, 0xFF1C1613); art.addView(artLetters, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            LayoutParams al = new LayoutParams(Math.round(420 * S), Math.round(420 * S), Gravity.CENTER_VERTICAL | Gravity.START); al.setMarginStart(Math.round(270 * S)); addView(art, al);
            LinearLayout list = column(c, Gravity.START);
            TextView title = txt(c, who, 46, 600, Ui.TEXT); title.setMaxWidth(Math.round(840 * S)); title.setPadding(Math.round(28 * S), 0, 0, 0); list.addView(title);
            for (int i = 0; i < cards.length; i++) list.addView(cards[i], top(-1, i == 0 ? 44 * S : 0));
            LayoutParams ll = new LayoutParams(Math.round(840 * S), -2, Gravity.CENTER_VERTICAL | Gravity.END); ll.setMarginEnd(Math.round(112 * S)); addView(list, ll);
        }

        private TextClock time(Context c, float sizePx, int wght, int color) {
            String pat = Acct.clockPattern(c, false).replace("a", "").trim();
            TextClock t = new TextClock(c); t.setFormat12Hour(pat); t.setFormat24Hour(pat); t.setTimeZone(Prayer.tz(c).getID());
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx * S * Acct.clockScale(c)); t.setTypeface(Ui.font(c, wght)); t.setTextColor(color); t.setIncludeFontPadding(false); t.setMaxLines(1); t.setHorizontallyScrolling(true);
            return t;
        }

        /** A picture in the theme's shape, with a ring while it is chosen. */
        static final class Portrait extends FrameLayout {
            private final Path path; private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            Portrait(Context c, int look, int i, int size) {
                super(c); setWillNotDraw(false);
                float u = c.getResources().getDisplayMetrics().widthPixels / 1920f, in = 14 * u;
                path = Look.portrait(look, i, size - 2 * in); path.offset(in, in);
                ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(8 * u); ring.setColor(0);
            }
            void ring(int color) { if (ring.getColor() == color) return; ring.setColor(color); invalidate(); }
            @Override public void draw(Canvas c) {
                c.save(); c.clipPath(path); super.draw(c); c.restore();
                if (ring.getColor() != 0) c.drawPath(path, ring);
            }
        }

        /** Text drawn from the Figma sizes, a touch larger for the sofa. */
        TextView txt(Context c, String s, float sizePx, int wght, int color) {
            TextView t = new TextView(c);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx * S * Ui.pageScale(c) * (sizePx >= 40 ? 1.08f : 1.15f));
            t.setTypeface(Ui.face(c, sizePx, wght)); t.setTextColor(color); t.setText(s);
            t.setSingleLine(); t.setIncludeFontPadding(false);
            return t;
        }

        static String initials(String n) {
            String[] w = n.trim().split("\\s+");
            String a = w.length > 1 ? w[0].substring(0, 1) + w[1].substring(0, 1) : n.trim().substring(0, Math.min(2, n.trim().length()));
            return a.toUpperCase();
        }

        /** One profile: its picture with the name under it, or (Classic) a line of the list. */
        private LinearLayout card(Context c, int i, String letters, int color, String name, String caption) {
            LinearLayout card = new LinearLayout(c); card.setClipChildren(false); card.setContentDescription(caption == null ? name : name + ", " + caption);
            TextView n = txt(c, name, look == Look.CLEAN ? 26 : 30, 600, Ui.TEXT); n.setTag("n"); n.setMaxWidth(Math.round(420 * S)); n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView cap = txt(c, caption == null ? "" : caption, look == Look.CLASSIC ? 24 : 19, 500, 0xCCFFF6EC); cap.setTag("2");
            card.setTag(new Object[]{letters, color});
            if (look == Look.CLASSIC) {
                card.setGravity(Gravity.CENTER_VERTICAL); card.setPadding(Math.round(28 * S), Math.round(26 * S), Math.round(28 * S), Math.round(26 * S));
                card.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); card.addView(cap); card.setBackground(Look.face(c, 0));
                return card;
            }
            card.setOrientation(LinearLayout.VERTICAL); card.setGravity(Gravity.CENTER_HORIZONTAL);
            int size = Math.round((look == Look.FLOW ? KEYS.length > 2 ? 300 : 380 : look == Look.CLEAN ? 168 : 228) * S);
            Portrait tile = new Portrait(c, look, i, size);
            tile.setBackgroundColor(look != Look.FLOW || Skin.on(c) != null ? color : new int[]{Flow.LILAC, Flow.PEACH, 0xFFB8E0C2}[i % 3]);
            TextView l = txt(c, letters, look == Look.FLOW ? 110 : look == Look.CLEAN ? 52 : 72, 700, Ui.luminance(color) < 0.25 ? 0xFFFFFFFF : 0xFF1C1613); l.setLetterSpacing(-0.02f);
            tile.addView(l, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            card.addView(tile, new LinearLayout.LayoutParams(size, size));
            if (look == Look.FLOW) { n.setPadding(Math.round(34 * S), Math.round(16 * S), Math.round(34 * S), Math.round(16 * S)); n.setBackground(Look.face(c, 40 * S)); }
            card.addView(n, top(-2, (look == Look.FLOW ? 28 : 18) * S));
            cap.setVisibility(caption == null ? View.INVISIBLE : View.VISIBLE); // keeps the columns level
            card.addView(cap, top(-2, 14 * S));
            if ("main".equals(KEYS[i])) photo(c, tile);
            return card;
        }

        /** The viewer's own photo in place of the initials, once it is read. */
        private void photo(Context c, FrameLayout tile) {
            Avatar.load(c, bm -> {
                android.widget.ImageView ph = new android.widget.ImageView(c); ph.setTag("photo");
                ph.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                ph.setImageBitmap(bm);
                tile.addView(ph, new FrameLayout.LayoutParams(-1, -1));
            });
        }

        void render() {
            Context c = getContext(); long d = Ui.dur(c, Ui.MED);
            int ring = Ui.highContrast(c) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : look == Look.FLOW ? Flow.LILAC : Color.WHITE;
            for (int i = 0; i < cards.length; i++) {
                boolean f = i == sel; LinearLayout card = cards[i];
                if (look == Look.CLASSIC) { ((Look.Face) card.getBackground()).set(f, false); Look.repaint(card, Look.ink(c, f, false), Look.ink2(c, f, false)); continue; }
                card.animate().scaleX(f ? 1f : 0.88f).scaleY(f ? 1f : 0.88f).alpha(f ? 1f : look == Look.FLOW ? 0.85f : 0.65f).setDuration(d).setInterpolator(Ui.out()).start();
                ((Portrait) card.getChildAt(0)).ring(f ? ring : 0);
                if (look == Look.FLOW) { TextView n = (TextView) card.getChildAt(1); ((Look.Face) n.getBackground()).set(f, false); n.setTextColor(Look.ink(c, f, false)); }
            }
            if (art != null) {
                Object[] k = (Object[]) cards[sel].getTag(); art.setBackgroundColor((int) k[1]); artLetters.setText((String) k[0]);
                View old = art.findViewWithTag("photo"); if (old != null) art.removeView(old);
                if ("main".equals(KEYS[sel])) { int at = sel; Avatar.load(c, bm -> { if (sel != at || art.findViewWithTag("photo") != null) return; android.widget.ImageView ph = new android.widget.ImageView(c); ph.setTag("photo"); ph.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP); ph.setImageBitmap(bm); art.addView(ph, new FrameLayout.LayoutParams(-1, -1)); }); }
            }
            CharSequence name = cards[sel].getContentDescription();
            if (name != null) cards[sel].announceForAccessibility(name);
        }

        boolean key(KeyEvent e) {
            int k = e.getKeyCode();
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) {
                    if (k == (look == Look.CLASSIC ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_LEFT) && sel > 0) { sel--; render(); }
                    if (k == (look == Look.CLASSIC ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_RIGHT) && sel < cards.length - 1) { sel++; render(); }
                    if (isOk(k)) okDown = true;
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP && isOk(k)) {
                boolean fire = !e.isCanceled() && (okDown || e.getDownTime() == e.getEventTime());
                okDown = false;
                if (fire) onPick.pick(KEYS[sel]);
            }
            return true;
        }
    }

}
