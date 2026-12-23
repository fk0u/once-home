package tv.clean.home.theme.material;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;
import tv.clean.home.theme.Widgets;

/** Material Design 3: tonal flat surfaces, large rounded shapes. */
public final class MaterialTheme extends Theme {
    @Override public String id() { return "material"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
    @Override public EnumSet<Part> offered() { return EnumSet.of(Part.HERO, Part.CHANNELS, Part.CLOCK); } // what Material Flow's one Home has
    @Override public java.util.List<tv.clean.home.theme.Component> components() { return java.util.Collections.singletonList(new Widgets("material")); }
}
