package tv.clean.home.theme.minimal;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Clean: the wallpaper, the clock and the dock; the modules beside them only when someone asks for them. */
public final class MinimalTheme extends Theme {
    @Override public String id() { return "minimal"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.noneOf(Part.class); }
    @Override public java.util.List<tv.clean.home.theme.Component> components() { return java.util.Collections.singletonList(new tv.clean.home.theme.Widgets("minimal")); }
    @Override public EnumSet<Part> offered() { return EnumSet.of(Part.WIDGETS); } // off unless asked for: Clean stays clean
}
