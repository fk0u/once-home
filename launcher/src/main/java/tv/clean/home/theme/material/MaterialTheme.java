package tv.clean.home.theme.material;

import java.util.EnumSet;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;

/** Material Design 3: tonal flat surfaces, large rounded shapes. */
public final class MaterialTheme extends Theme {
    @Override public String id() { return "material"; }
    @Override public EnumSet<Part> defaults() { return EnumSet.of(Part.GREETING, Part.HERO, Part.CHANNELS, Part.CLOCK); }
}
