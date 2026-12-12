package tv.clean.home.theme.mac;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import tv.clean.home.theme.Component;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Mac: macOS Sonoma/Sequoia desktop widgets and a centred Dock of small square icons. No hero text by default. */
public final class MacTheme extends Theme {
    @Override public String id() { return "mac"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.CLOCK, Part.WIDGETS); }
    @Override public EnumSet<Part> offered() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK, Part.WIDGETS); }
    @Override public List<Component> components() { return Collections.singletonList(new tv.clean.home.theme.Widgets("mac")); }
}
