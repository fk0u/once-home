package tv.clean.home.theme;

/** The pieces of the Home screen a theme can show or hide. Each theme sets its defaults;
 *  the user can switch any of them in Settings → Display & text (pref "part_<theme>_<part>"). */
public enum Part {
    GREETING("greet"),   // "Good afternoon, ONCE" eyebrow
    HERO("hero"),        // the focused app's title, subtitle and action button
    CHANNELS("channels"),// the "on now" channel cards above the dock
    CLOCK("clock"),      // the top-bar clock
    WIDGETS("widgets");  // theme widgets (Mac: weather, calendar, prayer, now playing)

    public final String key;
    Part(String key) { this.key = key; }
}
