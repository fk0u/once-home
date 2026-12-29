package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.MyTheme;

/** The viewer's own theme on this TV: which one is on, the ones that were saved, and what it changes. The CSS itself is read
 *  in core ({@link MyTheme}). A theme sits on one of the Homes ({@code home_style}); switching it off puts back every setting it touched. */
final class Skin {
    private Skin() {}
    static final int MAX = 12;
    private static final String CSS = "my_theme", UNDO = "my_theme_undo", ALL = "my_themes";
    private static String readCss = ""; private static MyTheme read;

    private static MyTheme dark, light;
    private static boolean picture;

    /** ONCE Live is open inside Home: it lies over a picture, so it keeps the dark side. Says whether the colours have to be read again. */
    static boolean picture(boolean on) { boolean turn = picture != on; picture = on; return turn && Ui.DOT; }

    /** The colours every screen draws in when they are not the look's usual ones: the viewer's own theme, or those of the
     *  Nothing look. Its light side is for Home and Home's pages; a screen over a picture (ONCE Live, the players) stays dark. */
    static MyTheme on(Context c) {
        if (!"nothing".equals(Cfg.p(c).getString("home_style", "tvos"))) return mine(c);
        if (!picture && home(c) && "light".equals(tv.clean.home.theme.Variant.of(c, "nothing"))) return light != null ? light : (light = MyTheme.nothing(true));
        return dark != null ? dark : (dark = MyTheme.nothing(false));
    }

    private static boolean home(Context c) {
        while (c instanceof android.content.ContextWrapper && !(c instanceof android.app.Activity)) c = ((android.content.ContextWrapper) c).getBaseContext();
        return c instanceof Home;
    }

    /** The theme the viewer wrote or picked, or null. */
    static MyTheme mine(Context c) {
        SharedPreferences p = Cfg.p(c);
        String css = p.getString(CSS, "");
        if (css.isEmpty()) return null;
        if (!css.equals(readCss)) { read = MyTheme.parse(css).getTheme(); readCss = css; }
        return read.getLayout().equals(p.getString("home_style", "tvos")) ? read : null;
    }

    /** Puts [text] on. The caller redraws the Home (recreate). */
    static void use(Context c, String text) {
        String css = text.trim(); // Android's settings file pads a value that ends in a new line
        off(c);
        MyTheme t = MyTheme.parse(css).getTheme();
        SharedPreferences p = Cfg.p(c), hp = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit(); JSONObject undo = new JSONObject();
        String l = t.getLayout();
        put(p, e, undo, "home_style", l);
        put(p, e, undo, "variant_" + l, "default");
        put(p, e, undo, "clean_bg", "wall");
        put(p, e, undo, "content_first", false); // that Home has one arrangement and its own colours
        if (!t.getFont().isEmpty()) put(p, e, undo, "ui_font", t.getFont());
        tv.clean.home.theme.Theme look = tv.clean.home.theme.Theme.of(l);
        for (tv.clean.home.theme.Part part : look.offered()) { // a part the theme says nothing about keeps the look's own default
            boolean hidden = t.getHidden().contains(part == tv.clean.home.theme.Part.GREETING ? "greeting" : part.key);
            if (hidden || !look.defaults().contains(part)) put(p, e, undo, "part_" + l + "_" + part.key, !hidden && look.defaults().contains(part));
            else put(p, e, undo, "part_" + l + "_" + part.key, true);
        }
        if ("minimal".equals(l)) put(p, e, undo, "min_greet", !t.getHidden().contains("greeting"));
        try { undo.put("wall_pick", hp.getString("wall_pick", "theme")); } catch (JSONException ignored) {}
        hp.edit().putString("wall_pick", "theme").commit(); // its background is part of the theme
        e.putString(UNDO, undo.toString()).putString(CSS, css).commit();
        changed(c);
    }

    /** Takes the theme off and puts back the settings from before it. */
    static void off(Context c) {
        SharedPreferences p = Cfg.p(c);
        if (p.getString(CSS, "").isEmpty()) return;
        SharedPreferences.Editor e = p.edit().remove(CSS).remove(UNDO);
        try {
            JSONObject undo = new JSONObject(p.getString(UNDO, "{}"));
            for (java.util.Iterator<String> it = undo.keys(); it.hasNext(); ) {
                String k = it.next(); Object v = undo.get(k);
                if (k.equals("wall_pick")) c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString(k, String.valueOf(v)).commit();
                else if (v == JSONObject.NULL) e.remove(k);
                else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
                else e.putString(k, String.valueOf(v));
            }
        } catch (JSONException ignored) {}
        e.commit();
        changed(c);
    }

    private static void put(SharedPreferences p, SharedPreferences.Editor e, JSONObject undo, String k, Object v) {
        Object old = p.getAll().get(k);
        try { undo.put(k, old == null ? JSONObject.NULL : old); } catch (JSONException ignored) {}
        if (v instanceof Boolean) e.putBoolean(k, (Boolean) v); else e.putString(k, (String) v);
    }

    private static void changed(Context c) { Hero.defaultWall = null; DeviceProfiler.refresh(c); }

    // ------------------------------------------------------------------ saved themes, newest first; a name is one theme

    static List<String> saved(Context c) {
        List<String> out = new ArrayList<>();
        try { JSONArray a = new JSONArray(Cfg.p(c).getString(ALL, "[]")); for (int i = 0; i < a.length(); i++) out.add(a.getString(i)); } catch (JSONException ignored) {}
        return out;
    }

    /** Keeps [text] under its own name, over an older one of that name. False when the shelf is full. */
    static synchronized boolean save(Context c, String text) {
        String css = text.trim();
        List<String> all = without(saved(c), name(css));
        if (all.size() >= MAX) return false;
        all.add(0, css);
        Cfg.p(c).edit().putString(ALL, new JSONArray(all).toString()).commit();
        return true;
    }

    static synchronized void delete(Context c, String name) {
        Cfg.p(c).edit().putString(ALL, new JSONArray(without(saved(c), name)).toString()).commit();
    }

    private static List<String> without(List<String> all, String name) {
        List<String> out = new ArrayList<>();
        for (String x : all) if (!name(x).equalsIgnoreCase(name)) out.add(x);
        return out;
    }

    static String name(String css) { return MyTheme.parse(css).getTheme().getName(); }

    // ------------------------------------------------------------------ drawing

    /** The theme's background, at most 480 x 270 and stretched by the view: it is only soft light, and in full colour at that size it
     *  takes half a megabyte and shows no bands. */
    static Bitmap wall(MyTheme t, int w, int h) {
        int sw = Math.max(2, Math.min(w, 480)), sh = Math.max(2, Math.min(h, 270));
        return Bitmap.createBitmap(t.paint(sw, sh), sw, sh, Bitmap.Config.ARGB_8888);
    }

    static int shade(int color, float f) { // 1 = as it is, below darker, above lighter
        float[] hsv = new float[3]; android.graphics.Color.colorToHSV(color, hsv); hsv[2] = Math.max(0, Math.min(1, hsv[2] * f));
        return android.graphics.Color.HSVToColor(hsv);
    }
}
