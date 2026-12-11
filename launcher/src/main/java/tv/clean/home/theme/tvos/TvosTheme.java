package tv.clean.home.theme.tvos;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** tvOS (default): liquid glass, editorial hero, channel cards over the Live TV tile. */
public final class TvosTheme extends Theme {
    @Override public String id() { return "tvos"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
}
