package tv.clean.home;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import tech.kousozo.tahoetv.core.M3u;

/** JioStream: the viewer's own JioTV Go server (github.com/rabilrbl/jiotv_go) on the home network, signed in with
 *  their own Jio account there. ONCE only reads its playlist (<server>/playlist.m3u) and adds those channels to
 *  Live TV; nothing is fetched unless the viewer set the address (phone setup page, or Config "jiostream_url"). */
final class JioStream {
    private JioStream() {}

    /** "192.168.1.10:5001" → "http://192.168.1.10:5001"; trailing slashes and a pasted "/playlist.m3u" dropped. */
    static String normalize(String u) {
        u = u == null ? "" : u.trim();
        if (u.isEmpty()) return "";
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://" + u;
        u = u.replaceAll("/playlist\\.m3u.*$", "").replaceAll("/+$", "");
        return u;
    }

    static List<M3u.Channel> append(Context c, List<M3u.Channel> base) {
        String s = normalize(Cfg.p(c).getString("jiostream_url", ""));
        if (s.isEmpty()) return base;
        try {
            List<M3u.Channel> jio = M3u.INSTANCE.parse(Net.get(s + "/playlist.m3u"));
            if (jio.isEmpty()) return base;
            List<M3u.Channel> out = new ArrayList<>(base);
            out.addAll(jio);
            return out;
        } catch (Exception e) {
            return base; // server off or unreachable: the usual channels only
        }
    }
}
