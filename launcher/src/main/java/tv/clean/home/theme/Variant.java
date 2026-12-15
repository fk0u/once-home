package tv.clean.home.theme;

import android.content.Context;

/** A theme's variations from the Figma drafts (docs/design/THEME-DRAFTS.md): the first id is the theme as it was,
 *  the other three are the drafted variations. Chosen in Settings → Display & text, saved per theme
 *  (pref "variant_<theme>"), so switching looks keeps each theme's own choice. */
public final class Variant {
    private Variant() {}

    public static String[] ids(String theme) {
        switch (theme) {
            case "material": return new String[]{"default", "teal", "mono", "contrast"};
            case "classic": return new String[]{"default", "linen", "black", "blue"};
            case "compact": return new String[]{"default", "light", "dark", "colourful"};
            case "mac": return new String[]{"default", "hills", "forest", "night"};
            case "minimal": return new String[]{"default", "gameoff", "light", "kids"};
            default: return new String[]{"default", "day", "night", "kids"};
        }
    }

    public static String of(Context c) { return of(c, Theme.prefs(c).getString("home_style", "tvos")); }

    public static String of(Context c, String theme) {
        String v = Theme.prefs(c).getString("variant_" + theme, "default");
        for (String id : ids(theme)) if (id.equals(v)) return v;
        return "default";
    }

    public static void set(Context c, String theme, String v) { Theme.prefs(c).edit().putString("variant_" + theme, v).commit(); }

    /** The current look and variation, as "theme/variant", e.g. "mac/forest". */
    public static boolean is(Context c, String theme, String v) {
        String t = Theme.prefs(c).getString("home_style", "tvos");
        return t.equals(theme) && of(c, t).equals(v);
    }

    /** Light variations draw dark text on a light Home (Ringkas Light/Colourful, Clean paper white). */
    public static boolean light(Context c) {
        String t = Theme.prefs(c).getString("home_style", "tvos"), v = of(c, t);
        return ("compact".equals(t) && ("light".equals(v) || "colourful".equals(v))) || ("minimal".equals(t) && "light".equals(v));
    }

    /** Kids variations: a big "Halo, Kakak!" greeting and no hero text (tvOS Kids, Clean Kids). */
    public static boolean kids(Context c) {
        String t = Theme.prefs(c).getString("home_style", "tvos"), v = of(c, t);
        return "kids".equals(v);
    }
}
