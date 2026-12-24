package tv.clean.home.theme;

import android.content.Context;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** What a theme component may use from the Home screen. Home implements it, so components live
 *  in their own theme folders without reaching into Home's internals. */
public interface Host {
    Context ctx();
    FrameLayout layer();            // the full-screen Home layer components add their views to
    float px(float dp);
    int screenW(); int screenH(); int margin();
    int floor();                    // where the dock begins
    String lang();
    TextView label(float sizeSp, int weight, int color);
    JSONObject weatherNow();        // Open-Meteo "current", or null
    JSONObject weatherDaily();      // Open-Meteo "daily", or null
    String weatherText(int code);
    String nextPrayerLine();        // "Maghrib 18.00", or "" when unknown
    String nextPrayerCountdown();   // "1 h 28 m", or ""
    JSONObject phoneMedia();        // what the paired phone is playing, or null
    java.util.TimeZone zone();
    java.util.List<String[]> modules(); // what the widgets show, in order: {type, heading, large line, second line, more lines…}
}
