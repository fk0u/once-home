package tv.clean.home.theme;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

/** A Home theme: its id, which parts it shows by default, and its own components.
 *  Each theme lives in its own folder (tvos, material, classic, compact, mac, minimal). */
public abstract class Theme {
    public abstract String id();
    /** Parts shown until the user switches them. */
    public abstract EnumSet<Part> defaults();
    /** Parts this theme offers a switch for in Settings. */
    public EnumSet<Part> offered() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
    /** Components only this theme has (built fresh each time the theme is applied). */
    public List<Component> components() { return Collections.emptyList(); }

    public final boolean on(Context c, Part p) {
        return prefs(c).getBoolean("part_" + id() + "_" + p.key, defaults().contains(p));
    }
    public final void set(Context c, Part p, boolean v) { prefs(c).edit().putBoolean("part_" + id() + "_" + p.key, v).apply(); }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cfg", Context.MODE_PRIVATE); }

    public static Theme of(Context c) { return of(prefs(c).getString("home_style", "tvos")); }

    public static Theme of(String id) {
        switch (id) {
            case "material": return new tv.clean.home.theme.material.MaterialTheme();
            case "classic": return new tv.clean.home.theme.classic.ClassicTheme();
            case "compact": return new tv.clean.home.theme.compact.CompactTheme();
            case "mac": return new tv.clean.home.theme.mac.MacTheme();
            case "minimal": return new tv.clean.home.theme.minimal.MinimalTheme();
            case "nothing": return new tv.clean.home.theme.nothing.NothingTheme();
            default: return new tv.clean.home.theme.tvos.TvosTheme();
        }
    }
}
