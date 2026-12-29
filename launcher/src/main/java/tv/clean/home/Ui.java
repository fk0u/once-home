package tv.clean.home;

import tech.kousozo.tahoetv.core.Brand;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.*;
import android.widget.TextView;

/** Design tokens and small helpers for the tvOS-26-style UI. Every view takes its numbers from here. */
final class Ui {
    // Colour: text at three emphasis levels on dark glass / photos.
    static int TEXT = Brand.SNOW, TEXT_2 = Brand.TEXT_2, TEXT_3 = Brand.TEXT_3; // the viewer's own theme may tint them
    static final int GLASS = 0x5C17171A, GLASS_STRONG = 0xE6141417, GLASS_FOCUS = 0x47FFFFFF;
    // Brand colours live in core Brand (shared with the phone and desktop apps; docs/brand/BRAND.md).
    static final int INK = Brand.INK;
    static final int LIVE = Brand.LIVE, GOOD = Brand.PINE, SUN = Brand.SUN, NIGHT = Brand.NIGHT;

    // Type scale: Apple HIG tvOS sizes (px at 1080p) halved to dp on this 2x display:
    // Title1 76 → 38, Title3 48 → 24, Body 29 → 15, Caption 23 → 12. DISPLAY is the lock/sheet clock.
    static final float DISPLAY = Brand.TV_DISPLAY, TITLE = Brand.TV_TITLE, HEADLINE = Brand.TV_HEADLINE, BODY = Brand.TV_BODY, CAPTION = Brand.TV_CAPTION;

    // tvOS safe area at 1080p: 60 px top/bottom, 80 px sides (→ 30 / 40 dp). Content never goes past it.
    static final float SAFE_TOP = 30, SAFE_SIDE = 56;

    // Radii (dp) and motion (ms).
    static final float R_MED = 18, R_LARGE = 28;
    // Theme tokens: set once per launch by applyTheme(), so every screen (Home, sheets, Settings, Live) follows the look.
    static int ACCENT = Brand.CYAN, ON_ACCENT = Brand.ON_CYAN, RING = Brand.FOCUS_RING;
    static float R_SMALL = 12;
    static int PANEL = 0xFF2A211C, SCRIM = 0xFF15100D; // sheets over Home (Control Center) and the dim behind them: ONCE cocoa, or the viewer's own theme
    static int BG_TOP = 0xFF2A211C, BG_BOTTOM = 0xFF15100D; // full-screen pages (Settings): ONCE cocoa unless the look has its own

    /** The look's accent, focus ring and small radius: tvOS (ONCE ember, white ring), Material 3 Expressive (lilac primary,
     *  extra-large shapes), Mac (system blue), Classic 2013 (Apple TV blue glow, tight corners), Compact (One UI blue). */
    static boolean HEAVY;
    /** The Nothing look: headings and large numbers in dots, no shadows; DOTS is off in a language the dot letters do not cover. */
    static boolean DOT, DOTS;
    private static boolean PAPER;

    /** A white the pages are drawn with on dark, or the near-black on top of it: the other way round on paper white. */
    static int w(int c) { return !PAPER ? c : (c & 0xFFFFFF) == 0xFFFFFF ? c & 0xFF000000 | 0x111112 : (c & 0xFFFFFF) == 0x141416 || (c & 0xFFFFFF) == 0x1C1613 ? c | 0xFFFFFF : c; }
    /** The strong glass of a bar or a card over the page. */
    static int glass() { return DOT ? PANEL : GLASS_STRONG; }
    /** What a QR code is drawn on. */
    static int paper() { return DOT ? 0xFFFFFFFF : TEXT; }
    /** Filled (primary) button colours and button corner radius per look: tvOS keeps its warm white pill, the others use their accent. */
    static int PRIMARY = 0xFFFFF6EC, ON_PRIMARY = 0xFF1C1613, R_BTN = 999, LIVE_BADGE = 0xFFD92D20;
    /** Card corner radius, the deep page colour of full-screen Live screens, and the soft-text tint (tvOS warm, others neutral). */
    static int R_CARD = 28, DEEP = 0xFF07080D, SOFT = 0xFFF6EC;
    /** The default warm look (tvOS/Minimal): the rendered brand film and cocoa wallpaper scrims are made for it. */
    static boolean WARM = true;
    /** [color] at [alpha] (0–255): theme tints for scrims, soft text and selected fills. */
    static int a(int alpha, int color) { return (alpha << 24) | (color & 0xFFFFFF); }
    static void applyTheme(Context c) { applyTheme(c, Cfg.p(c).getString("home_style", "tvos")); }
    /** Onboarding previews a look before it is saved: the same tokens for a style that is not in the prefs yet. */
    static void applyTheme(Context c, String s) {
        LOOK = s;
        tech.kousozo.tahoetv.core.MyTheme own = Skin.on(c);
        DOT = "nothing".equals(s); DOTS = DOT && "en id ms de es fr pt tr".contains(TvViewer.get(c).getLanguage());
        if (own == null && DOT) own = tech.kousozo.tahoetv.core.MyTheme.nothing(false); // onboarding previews it before it is saved
        PAPER = DOT && own != null && Color.red(own.getText()) < 0x80;
        if (own != null && !own.getLayout().equals(s)) own = null; // onboarding is previewing another look
        Flow.palette("material".equals(s) ? own : null);
        TEXT = own == null ? Brand.SNOW : own.getText(); TEXT_2 = own == null ? Brand.TEXT_2 : a(0xCC, TEXT); TEXT_3 = own == null ? Brand.TEXT_3 : a(0xA8, TEXT);
        ACCENT = Brand.CYAN; ON_ACCENT = Brand.ON_CYAN; RING = Brand.FOCUS_RING; R_SMALL = 12; BG_TOP = 0xFF2A211C; BG_BOTTOM = 0xFF15100D;
        switch (s) {
            case "material": ACCENT = Flow.LILAC; ON_ACCENT = Flow.ON_LILAC; RING = Flow.LILAC; R_SMALL = 28; BG_TOP = Flow.BG; BG_BOTTOM = Flow.BG2; break; // Material Flow
            case "minimal": ACCENT = 0xFFFFFFFF; ON_ACCENT = 0xFF111113; RING = 0xFFFFFFFF; BG_TOP = 0xFF1E1E22; BG_BOTTOM = 0xFF0B0B0D; break; // Clean: white on the wallpaper, no colour of its own
            case "mac": ACCENT = 0xFF0A84FF; ON_ACCENT = 0xFFFFFFFF; RING = 0xFF0A84FF; BG_TOP = 0xFF2C2C2E; BG_BOTTOM = 0xFF161618; break;
            case "classic": ACCENT = 0xFF3D8EF0; ON_ACCENT = 0xFFFFFFFF; RING = 0xFF8CC4FF; R_SMALL = 6; BG_TOP = 0xFF30343A; BG_BOTTOM = 0xFF050506; break;
            case "compact": ACCENT = 0xFF3E91FF; ON_ACCENT = 0xFFFFFFFF; R_SMALL = 18; BG_TOP = 0xFF1F1F23; BG_BOTTOM = 0xFF000000; break;
        }
        switch (s + "/" + tv.clean.home.theme.Variant.of(c, s)) { // the Figma variations (docs/design/THEME-DRAFTS.md)
            case "classic/black": BG_TOP = 0xFF0A0A0A; BG_BOTTOM = 0xFF000000; break;
            case "classic/blue": ACCENT = 0xFF5AA7FF; ON_ACCENT = 0xFF0C2140; RING = 0xFFFFFFFF; BG_TOP = 0xFF2F5D92; BG_BOTTOM = 0xFF0C2140; break;
            case "mac/night": BG_TOP = 0xFF1C1C1E; BG_BOTTOM = 0xFF0A0A0C; break;
        }
        boolean tv = "tvos".equals(s) || "minimal".equals(s);
        PRIMARY = tv ? TEXT : ACCENT; ON_PRIMARY = tv ? 0xFF1C1613 : ON_ACCENT;
        R_BTN = "mac".equals(s) ? 12 : "classic".equals(s) ? 6 : "compact".equals(s) ? 26 : 999;
        LIVE_BADGE = "material".equals(s) ? Flow.LIVE : 0xFFD92D20; // the LIVE badge red; both keep white text above 4.5:1
        R_CARD = "mac".equals(s) ? 14 : "classic".equals(s) ? 6 : "compact".equals(s) ? 26 : 28;
        WARM = tv; DEEP = tv ? 0xFF07080D : BG_BOTTOM; SOFT = tv ? 0xFFF6EC : 0xFFFFFF;
        HEAVY = "material".equals(s) || "compact".equals(s); // Material Flow and One UI set headings in heavier type
        PANEL = 0xFF2A211C; SCRIM = 0xFF15100D;
        if (own != null) {
            ACCENT = own.getAccent(); ON_ACCENT = own.getOnAccent(); RING = own.getFocus();
            BG_TOP = own.colorAt(0.35f, 0.05f); BG_BOTTOM = own.colorAt(0.65f, 0.95f); DEEP = BG_BOTTOM; SOFT = TEXT & 0xFFFFFF; WARM = false;
            SCRIM = Tile.blend(BG_BOTTOM | 0xFF000000, 0xFF000000, 0.45f); PANEL = Tile.blend(SCRIM, own.getSurface() | 0xFF000000, 0.4f);
            PRIMARY = own.getButtonFill(); ON_PRIMARY = own.getButtonInk(); R_BTN = own.getButtonRadius(); R_CARD = own.getRadius(); R_SMALL = own.getRadius() * 0.6f;
            LIVE_BADGE = own.getLive();
            if (DOT) { SCRIM = BG_BOTTOM; PANEL = own.getSurface(); }
            GlassDrawable.custom(own.getSurface(), own.getRadius(), own.getGlass() && !Cfg.lite(c, s));
            return;
        }
        GlassDrawable.skin(Home.skinFor(s, Cfg.lite(c, s))); // every screen (Live too, even opened cold) draws in the look's surfaces
    }
    /** The light side of the Nothing look belongs to Home and its pages: a screen over a picture (ONCE Live, the players) takes the dark one. */
    static final class Sides implements android.app.Application.ActivityLifecycleCallbacks {
        private void take(android.app.Activity a) { if (DOT && tv.clean.home.theme.Variant.light(a) && !(a instanceof Onboarding)) applyTheme(a); }
        @Override public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { take(a); }
        @Override public void onActivityResumed(android.app.Activity a) { take(a); }
        @Override public void onActivityStarted(android.app.Activity a) {}
        @Override public void onActivityPaused(android.app.Activity a) {}
        @Override public void onActivityStopped(android.app.Activity a) {}
        @Override public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) {}
        @Override public void onActivityDestroyed(android.app.Activity a) {}
    }

    static final int FAST = Brand.MOTION_FAST, MED = Brand.MOTION_MED, SLOW = Brand.MOTION_SHEET;

    static final SparseArray<Typeface> fonts = new SparseArray<>();

    /** Settings → Display → font: "quicksand" (default in every look but Clean), "outfit" (Clean's default), "system" or "serif". */
    static String LOOK; // the look the tokens were last applied for (onboarding previews one before it is saved)
    static String fontName(Context c) { String s = LOOK != null ? LOOK : Cfg.p(c).getString("home_style", "tvos"); return Cfg.p(c).getString("ui_font", "minimal".equals(s) || "nothing".equals(s) || "material".equals(s) ? "outfit" : "quicksand"); } // Clean: Outfit, like its reference; Material Flow: Outfit, close to Pixel's Google Sans

    static Typeface font(Context c, int wght) { return font(c, fontName(c), wght); }

    /** The typeface for a text of [size] (on a 1920 px screen): dots for the headings and large numbers of the Nothing look. */
    static Typeface face(Context c, float size, int wght) { return DOTS && (size >= 58 || size >= 38 && wght >= 600) ? font(c, "dot", 400) : font(c, wght); }

    static Typeface font(Context c, String name, int wght) {
        if ("dot".equals(name)) { Typeface d = fonts.get(40000); if (d == null) { d = Typeface.createFromAsset(c.getAssets(), "OnceDot.ttf"); fonts.put(40000, d); } return d; }
        int key = wght + ("system".equals(name) ? 10000 : "serif".equals(name) ? 20000 : "outfit".equals(name) ? 30000 : 0);
        Typeface t = fonts.get(key);
        if (t == null) {
            try {
                String asset = "outfit".equals(name) ? "Outfit.ttf" : "Quicksand.ttf";
                if (!"quicksand".equals(name) && !"outfit".equals(name)) {
                    Typeface fam = "serif".equals(name) ? Typeface.SERIF : Typeface.SANS_SERIF;
                    t = android.os.Build.VERSION.SDK_INT >= 28 ? Typeface.create(fam, Math.max(100, Math.min(900, wght)), false)
                            : Typeface.create(fam, wght >= 600 ? Typeface.BOLD : Typeface.NORMAL);
                }
                else if (android.os.Build.VERSION.SDK_INT >= 26) t = new Typeface.Builder(c.getAssets(), asset).setFontVariationSettings("'wght' " + wght).build();
                else if ("outfit".equals(name)) t = Typeface.createFromAsset(c.getAssets(), "OnceSans.ttf"); // Android 6–7 draw a variable font at its thinnest:
                else t = Typeface.create(Typeface.createFromAsset(c.getAssets(), "OnceRound.ttf"), wght >= 600 ? Typeface.BOLD : Typeface.NORMAL); // these are one weight of the same two
            }
            catch (Exception e) { t = Typeface.DEFAULT; }
            fonts.put(key, t);
        }
        return t;
    }

    private static final android.util.SparseArray<android.content.res.ColorStateList> TINTS = new android.util.SparseArray<>();
    /** A cached single-colour tint: focus moves re-tint icons every frame, and ColorStateList.valueOf allocates each time. */
    static android.content.res.ColorStateList tint(int color) {
        android.content.res.ColorStateList t = TINTS.get(color);
        if (t == null) { t = android.content.res.ColorStateList.valueOf(color); TINTS.put(color, t); }
        return t;
    }

    static float dp(Context c, float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }

    /** Text size from Control Center (#181): normal 1.0, large 1.15, extra large 1.3. */
    static float textScale(Context c) {
        switch (Cfg.p(c).getString("text_size", "normal")) { case "large": return 1.15f; case "xlarge": return 1.3f; default: return 1f; }
    }
    /** The text size on pages laid out to fixed places: larger, but never so large that a line leaves its place. */
    static float pageScale(Context c) { return Math.min(1.15f, textScale(c)); }

    static TextView text(Context c, float sp, int wght, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp * textScale(c)); t.setTypeface(face(c, sp * 2, HEAVY && wght >= 600 ? Math.min(900, wght + 150) : wght)); t.setTextColor(color);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        if (!DOT) t.setShadowLayer(dp(c, 10), 0, dp(c, 1), 0x66000000);
        return t;
    }

    /** Caption in small caps with tracking, the "eyebrow" above editorial titles. */
    static TextView eyebrow(Context c, int color) {
        TextView t = text(c, CAPTION, 600, color);
        t.setLetterSpacing(0.12f); t.setAllCaps(true);
        return t;
    }

    /** Lucide icon (vector drawable), tinted. */
    static android.widget.ImageView icon(Context c, int res, float sizeDp, int color) {
        android.widget.ImageView v = new android.widget.ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        v.setLayoutParams(new android.widget.LinearLayout.LayoutParams((int) dp(c, sizeDp), (int) dp(c, sizeDp)));
        return v;
    }

    /** tvOS breadcrumb pill ("‹ [icon] Cuaca") for the top-left of full-screen sheets, and a clock pill for the top-right. */
    static android.widget.FrameLayout.LayoutParams crumb(android.widget.FrameLayout parent, int iconRes, String title) {
        Context c = parent.getContext();
        android.widget.LinearLayout pill = new android.widget.LinearLayout(c);
        pill.setGravity(android.view.Gravity.CENTER_VERTICAL);
        pill.setBackground(Look.panel(c, dp(c, 18), GLASS));
        pill.setPaddingRelative((int) dp(c, 8), (int) dp(c, 6), (int) dp(c, 14), (int) dp(c, 6));
        pill.addView(icon(c, R.drawable.ic_chevron_left, 16, TEXT_2));
        android.widget.ImageView i = icon(c, iconRes, 16, TEXT);
        ((android.widget.LinearLayout.LayoutParams) i.getLayoutParams()).setMarginStart((int) dp(c, 6));
        pill.addView(i);
        TextView t = text(c, 14, 500, TEXT); t.setText(title); t.setPaddingRelative((int) dp(c, 8), 0, 0, 0);
        pill.addView(t);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.START);
        lp.setMarginStart((int) dp(c, SAFE_SIDE - 16)); lp.topMargin = (int) dp(c, SAFE_TOP);
        parent.addView(pill, lp);
        TextView clock = text(c, 18, 500, TEXT);
        java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat(Acct.clockPattern(c, false), java.util.Locale.getDefault()); hm.setTimeZone(Prayer.tz(c)); // the clock of the viewer's city, as on the Home
        clock.setText(hm.format(new java.util.Date()));
        clock.setBackground(Look.panel(c, dp(c, 20), GLASS));
        clock.setPadding((int) dp(c, 14), (int) dp(c, 7), (int) dp(c, 14), (int) dp(c, 7));
        android.widget.FrameLayout.LayoutParams cl = new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.END);
        cl.setMarginEnd((int) dp(c, SAFE_SIDE - 16)); cl.topMargin = (int) dp(c, SAFE_TOP);
        parent.addView(clock, cl);
        return lp;
    }

    static ViewOutlineProvider round(float r) {
        return new ViewOutlineProvider() { public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } };
    }

    static void clip(View v, float r) { v.setOutlineProvider(round(r)); v.setClipToOutline(true); }

    /** System "remove animations" setting or the in-app "Reduce motion" toggle: 0 means skip motion. */
    static float motion(Context c) {
        if (Cfg.p(c).getBoolean("reduce_motion", false) || Cfg.lite(c)) return 0f;
        return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
    }

    /** Animation duration scaled by [motion]: 0 when motion is reduced. */
    static long dur(Context c, long ms) { return (long) (ms * Math.min(1f, motion(c))); }

    /** A short fade or slide that light devices keep: only "reduce motion" switches it off. */
    static long fade(Context c, long ms) { return Cfg.p(c).getBoolean("reduce_motion", false) ? 0 : ms; }

    /** High-contrast toggle (#41): solid focus ring and darker card backgrounds. */
    static boolean highContrast(Context c) { return Cfg.p(c).getBoolean("high_contrast", false); }
    /** Card fill: [normal] unless high contrast, then near-opaque black. */
    static int cardFill(Context c, int normal) { return highContrast(c) ? 0xF2000000 : normal; }
    /** Focus fill: high contrast uses the brand's yellow focus colour. */
    static int focusFill(Context c, int normal) { return highContrast(c) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : normal; }

    /** Focus background (#181): translucent fill plus a solid 3 dp ring (white, or yellow in high contrast) so the
     *  focused item is obvious from the sofa, including for older viewers. */
    static android.graphics.drawable.Drawable focusRing(Context c, float radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(highContrast(c) ? 0x33FFD60A : GLASS_FOCUS);
        g.setStroke((int) dp(c, tech.kousozo.tahoetv.core.Brand.FOCUS_RING_DP), highContrast(c) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : RING);
        return g;
    }

    /** The same around a picture, which keeps its own colours: no glass over it. */
    static android.graphics.drawable.Drawable focusFrame(Context c, float radius) {
        android.graphics.drawable.GradientDrawable g = (android.graphics.drawable.GradientDrawable) focusRing(c, radius);
        if (!highContrast(c)) g.setColor(0);
        return g;
    }

    /** Remote navigation click sound, when enabled in Control Center. */
    static void click(View v) {
        if (v == null || !Cfg.p(v.getContext()).getBoolean("click_sound", false)) return;
        // AudioManager with a volume plays even when Android's own touch sounds are off (View.playSoundEffect would not)
        android.media.AudioManager am = (android.media.AudioManager) v.getContext().getSystemService(Context.AUDIO_SERVICE);
        if (am != null) am.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 0.5f);
    }

    static boolean rtl(Context c) { return tech.kousozo.tahoetv.core.Region.isRtl(TvViewer.get(c).getLanguage()); }

    /** A screen's root. TV screens place their parts from the left and their D-pad follows that, so they are never mirrored
     *  (mirrored, everything piled up on the right edge); in Arabic only the letters run from right to left. */
    static void direction(View root) {
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (rtl(root.getContext())) root.getViewTreeObserver().addOnGlobalLayoutListener(() -> startLeft(root));
    }

    /** For the few parts laid out from start to end, with a D-pad that knows it: mirrored for right-to-left languages (#71). */
    static void mirror(View v) { v.setLayoutDirection(rtl(v.getContext()) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR); }

    /** Texts start at the left of their box in every language; Android would start Arabic at the right. */
    static void startLeft(View v) {
        if (v instanceof TextView) { TextView t = (TextView) v; int g = t.getGravity(); if ((g & android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == android.view.Gravity.START) t.setGravity(g & ~android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK | android.view.Gravity.LEFT); }
        else if (v instanceof android.view.ViewGroup && v.getLayoutDirection() == View.LAYOUT_DIRECTION_LTR) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) startLeft(((android.view.ViewGroup) v).getChildAt(i));
    }

    static android.view.animation.Interpolator spring() { return new OvershootInterpolator(1.05f); }
    /** Enter/exit ease-out, cubic-bezier(0.23, 1, 0.32, 1) (#178). */
    static android.view.animation.Interpolator out() { return OUT; }
    private static final android.view.animation.Interpolator OUT = curve(tech.kousozo.tahoetv.core.Brand.EASE_OUT), DRAWER = curve(tech.kousozo.tahoetv.core.Brand.EASE_DRAWER);
    /** Built once: allocating an interpolator on every focus move adds garbage on 1 GB sticks (motion.html#budget). */
    private static android.view.animation.Interpolator curve(float[] e) { return new android.view.animation.PathInterpolator(e[0], e[1], e[2], e[3]); }
    /** Sheets and page pushes, cubic-bezier(0.32, 0.72, 0, 1). */
    static android.view.animation.Interpolator drawer() { return DRAWER; }

    /** Text colour that reads on top of `bg`. */
    static int onColor(int bg) { return luminance(bg) > 0.55 ? INK : TEXT; }

    /** Relative luminance (same formula as Color.luminance, which needs Android 7). */
    static double luminance(int c) {
        double r = lin(Color.red(c)), g = lin(Color.green(c)), b = lin(Color.blue(c));
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }
    private static double lin(int v) { double x = v / 255.0; return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }

    /** Saturated, bright version of a colour, for glows. */
    static int vivid(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[1] = Math.min(1, hsv[1] * 1.5f + 0.15f); hsv[2] = Math.max(hsv[2], 0.85f);
        return Color.HSVToColor(hsv);
    }

    /** Average colour of a drawable (sampled at 16×9), for glows and transitions. */
    static int average(Drawable d) {
        Bitmap bm = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888);
        Rect old = d.copyBounds();
        d.setBounds(0, 0, 16, 9); d.draw(new Canvas(bm)); d.setBounds(old);
        int[] px = new int[16 * 9]; bm.getPixels(px, 0, 16, 0, 0, 16, 9);
        long r = 0, g = 0, b = 0; int n = 0;
        for (int p : px) { if (Color.alpha(p) < 128) continue; r += Color.red(p); g += Color.green(p); b += Color.blue(p); n++; }
        bm.recycle();
        return n == 0 ? 0xFF2C2C2E : Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
    }

    /** The small "Install" label on Music and Karkade while they are not on the TV yet. */
    static TextView installBadge(Context c, String lang, float textPx) {
        TextView t = new TextView(c);
        t.setText(tech.kousozo.tahoetv.core.I18n.get(lang, "common.install")); t.setTypeface(font(c, 700)); t.setTextColor(0xFFFFFFFF);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textPx); t.setIncludeFontPadding(false); t.setSingleLine();
        int p = Math.round(textPx * 0.5f); t.setPadding(Math.round(p * 1.6f), p, Math.round(p * 1.6f), p);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xB3000000);
        float r = textPx; g.setCornerRadii(new float[]{0, 0, 0, 0, 0, 0, r, r}); // sits in the banner's top right corner
        t.setBackground(g);
        return t;
    }

    /** Binds a channel logo (cached via [Logos]) onto an ImageView with fallback initials. */
    static void bindLogo(String url, android.widget.ImageView iv, TextView fallback, String name) {
        String init = tech.kousozo.tahoetv.core.Monogram.of(name);
        fallback.setText(init);
        iv.setTag(url);
        Bitmap hit = Logos.cached(url);
        iv.setImageBitmap(hit); logoTile(iv, hit);
        fallback.setVisibility(hit == null ? View.VISIBLE : View.INVISIBLE);
        if (url == null || hit != null) return;
        Logos.fetchAsync(url, b -> {
            if (url.equals(iv.getTag())) {
                iv.setImageBitmap(b); logoTile(iv, b);
                fallback.setVisibility(View.INVISIBLE);
            }
        });
    }

    static final String TILE = "logo-tile";
    /** A logo's own white tile (a parent tagged [TILE]) turns dark for a white logo, which would vanish on it. */
    private static void logoTile(View iv, Bitmap b) {
        if (!(iv.getParent() instanceof View)) return;
        View tile = (View) iv.getParent();
        if (TILE.equals(tile.getTag()) && tile.getBackground() instanceof android.graphics.drawable.GradientDrawable)
            ((android.graphics.drawable.GradientDrawable) tile.getBackground()).setColor(b != null && lightLogo(b) ? tech.kousozo.tahoetv.core.Brand.SURFACE_HI : 0xF5FFFFFF);
    }

    /** White or nearly, on a see-through background. A logo that fills its picture brings its own background. */
    private static final java.util.WeakHashMap<Bitmap, Boolean> LIGHT = new java.util.WeakHashMap<>(); // rows are rebuilt often, a logo is looked at once
    static boolean lightLogo(Bitmap b) {
        Boolean known = LIGHT.get(b);
        if (known == null) LIGHT.put(b, known = looksLight(b));
        return known;
    }
    private static boolean looksLight(Bitmap b) {
        int seen = 0, light = 0, edge = 0; float[] hsv = new float[3];
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int p = b.getPixel(x * b.getWidth() / 24, y * b.getHeight() / 24);
            if (Color.alpha(p) < 128) continue;
            if (x == 0 || y == 0 || x == 23 || y == 23) edge++;
            seen++; Color.colorToHSV(p, hsv);
            if (hsv[1] < 0.15f && hsv[2] > 0.8f) light++;
        }
        return seen > 0 && edge < 74 && light >= seen * 0.8f; // solid along 80 % of its 92 edge points: it brings its own background
    }

    /** An icon in the middle of a line of text, tinted and sized to the text: replaces emoji and symbol glyphs, which look different on every TV. */
    private static final class IconSpan extends android.text.style.ImageSpan {
        final boolean tintFixed;
        IconSpan(Drawable d, boolean tintFixed) { super(d, ALIGN_BOTTOM); this.tintFixed = tintFixed; }
        @Override public void draw(android.graphics.Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, android.graphics.Paint paint) {
            Drawable d = getDrawable();
            if (!tintFixed) d.setTint(paint.getColor()); // follows the text colour, so a focused (dark-on-white) row keeps its icons visible
            android.graphics.Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            int centre = y + (fm.descent + fm.ascent) / 2;
            canvas.save(); canvas.translate(x, centre - d.getBounds().height() / 2f); d.draw(canvas); canvas.restore();
        }
    }

    private static CharSequence iconSpan(Context c, int res, float sizePx, int color, boolean fixed) {
        Drawable d = c.getResources().getDrawable(res, null).mutate();
        d.setTint(color); int s = Math.round(sizePx); d.setBounds(0, 0, s, s);
        android.text.SpannableString sp = new android.text.SpannableString("\u00A0");
        sp.setSpan(new IconSpan(d, fixed), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sp;
    }

    /** Accent colours (gold star, cyan bell) keep their own colour; white and grey icons follow the text. */
    private static boolean colorFixed(int color) { return color == SUN || color == ACCENT; }

    /** [icon] [text] — the icon at the front, as tall as [t]'s text. */
    static CharSequence iconText(TextView t, int res, int color, CharSequence text) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(iconSpan(t.getContext(), res, t.getTextSize() * 1.05f, color, colorFixed(color)));
        if (text != null && text.length() > 0) b.append("  ").append(text);
        return b;
    }

    /** [text] [icon] — the icon at the end (a selected mark). */
    static CharSequence textIcon(TextView t, CharSequence text, int res, int color) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(text);
        b.append("   ").append(iconSpan(t.getContext(), res, t.getTextSize() * 1.05f, color, colorFixed(color)));
        return b;
    }

    /** A plain rounded rectangle: one fill, no shadow or blur (the Classic look). */
    static android.graphics.drawable.GradientDrawable solidRound(int color, float radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(color); g.setCornerRadius(radius); return g;
    }
}
