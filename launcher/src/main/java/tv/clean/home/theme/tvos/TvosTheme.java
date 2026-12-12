package tv.clean.home.theme.tvos;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;
import tv.clean.home.theme.Widgets;

/** tvOS (default): liquid glass, editorial hero, channel cards over the Live TV tile. */
public final class TvosTheme extends Theme {
    @Override public String id() { return "tvos"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
    /** Widgets are off until switched on in Settings; they take this theme's own skin. */
    @Override public EnumSet<Part> offered() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK, Part.WIDGETS); }
    @Override public java.util.List<tv.clean.home.theme.Component> components() { return java.util.Collections.singletonList(new Widgets("tvos")); }
}
