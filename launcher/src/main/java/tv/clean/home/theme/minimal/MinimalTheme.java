package tv.clean.home.theme.minimal;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Minimal: only the wallpaper, a clock block and the profile pill. Its clock block has its own options
 *  (position, size, greeting, Hijri, weather, prayer) under Settings → Display & text. */
public final class MinimalTheme extends Theme {
    @Override public String id() { return "minimal"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.noneOf(Part.class); }
    @Override public EnumSet<Part> offered() { return EnumSet.noneOf(Part.class); }
}
