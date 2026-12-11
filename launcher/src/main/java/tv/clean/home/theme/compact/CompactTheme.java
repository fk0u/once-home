package tv.clean.home.theme.compact;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Compact: One UI-style rounded cards, channel cards above every app. */
public final class CompactTheme extends Theme {
    @Override public String id() { return "compact"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
}
