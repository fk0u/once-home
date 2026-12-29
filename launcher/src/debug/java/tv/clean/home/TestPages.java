package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import java.lang.reflect.Constructor;

/** Opens a page of Home by its class name for tools/tv-pages.sh, and says which page is open. Only the adb shell can send this.
 *    am broadcast -n tech.kousozo.once.home/tv.clean.home.TestPages --es open Pengaturan [--ei arg 1 | --ez flag true]
 *  Without "open" it only answers; "close" closes what is open. */
public final class TestPages extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Home h = Home.live;
        String page = i.getStringExtra("open");
        if (h == null) { setResultData("no home"); return; }
        try {
            if ("close".equals(page)) h.closeSheet();
            else if (page != null) { h.closeSheet(); h.openSheet(make(h, page, i)); }
            setResultData(h.sheet == null ? "sheet=none" : "sheet=" + h.sheet.getClass().getName().replace("tv.clean.home.", ""));
        } catch (ReflectiveOperationException e) {
            Throwable t = e.getCause() == null ? e : e.getCause();
            android.util.Log.e("TestPages", page, t);
            setResultData("error " + t);
        }
    }

    private static View make(Home h, String page, Intent i) throws ReflectiveOperationException {
        if (page.equals("Weather$Panel")) return new Weather.Panel(h, h.weather == null ? new org.json.JSONObject() : h.weather); // Home opens it only once there is an answer
        Class<?> k = Class.forName("tv.clean.home." + page);
        for (Constructor<?> n : k.getDeclaredConstructors()) {
            Class<?>[] p = n.getParameterTypes();
            n.setAccessible(true);
            if (i.hasExtra("arg") ? p.length == 2 && p[1] == int.class : i.hasExtra("flag") ? p.length == 2 && p[1] == boolean.class : i.hasExtra("text") && p.length == 2 && p[1] == String.class)
                return (View) n.newInstance(h, i.hasExtra("arg") ? (Object) i.getIntExtra("arg", 0) : i.hasExtra("flag") ? (Object) i.getBooleanExtra("flag", false) : i.getStringExtra("text"));
            if (!i.hasExtra("arg") && !i.hasExtra("flag") && !i.hasExtra("text") && p.length == 1 && p[0].isAssignableFrom(Home.class)) return (View) n.newInstance(h);
            if (p.length == 2 && !p[1].isPrimitive() && p[1] != String.class && i.hasExtra("none")) return (View) n.newInstance(h, null); // PackSheet without an app, Weather before its answer
        }
        throw new NoSuchMethodException(page);
    }
}
