package tv.clean.home.theme.nothing;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Nothing: its Home is drawn whole by NothingHome, so there are no parts to switch. */
public final class NothingTheme extends Theme {
    @Override public String id() { return "nothing"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.noneOf(Part.class); }
    @Override public EnumSet<Part> offered() { return EnumSet.noneOf(Part.class); }
}
