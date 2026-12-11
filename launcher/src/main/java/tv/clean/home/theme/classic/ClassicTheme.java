package tv.clean.home.theme.classic;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Classic: flat 2013 Apple TV panels, live TV above a band of apps. */
public final class ClassicTheme extends Theme {
    @Override public String id() { return "classic"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
}
