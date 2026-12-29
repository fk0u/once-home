package tv.clean.home;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

import tech.kousozo.tahoetv.core.ControlPlane;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.ControlPlane.DeviceProfile;

/**
 * Freezes (ANR), native crashes and low-memory kills leave no Java exception, so DiagLog never sees them. On Android 11+
 * the system remembers why the process last died; send each new such exit once (with its trace) as a crash report.
 */
final class ExitReports {
    private ExitReports() {}

    static void flush(Context c, DeviceProfile profile) {
        if (Build.VERSION.SDK_INT < 30) return;
        new Thread(() -> {
            try {
                ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                SharedPreferences p = Cfg.p(c);
                long seen = p.getLong("exit_seen", 0);
                List<ApplicationExitInfo> list = new java.util.ArrayList<>(am.getHistoricalProcessExitReasons(null, 0, 0));
                java.util.Collections.reverse(list); // oldest first, so the watermark only moves past what was sent
                for (ApplicationExitInfo e : list) {
                    if (e.getTimestamp() <= seen) continue;
                    String why = reason(e.getReason(), e.getStatus());
                    // a kill while ONCE sat in the background (cached) is Android reclaiming memory for the app in front,
                    // not a crash: those were most of the "Killed" reports and buried the real ones (v4.0.6)
                    if (why != null && why.startsWith("Killed") && e.getImportance() >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED) why = null;
                    if (why != null) { // normal exits, user stops and updates are skipped
                        String msg = DiagLog.redact(why + " · " + e.getProcessName() + " · " + e.getDescription());
                        String log = msg + "\nimportance=" + e.getImportance() + " pss=" + e.getPss() + "kB rss=" + e.getRss() + "kB\n" + DiagLog.redact(trace(e)) + logBefore(e.getTimestamp());
                        if (!ControlPlane.sendReport(profile, "crash", msg, log)) break; // offline: retry on the next start
                    }
                    seen = e.getTimestamp();
                    p.edit().putLong("exit_seen", seen).apply();
                }
            } catch (Throwable t) {
                DiagLog.add("error", "exit reports: " + t);
            }
        }, "once-exit-report").start();
    }

    private static String reason(int r, int status) {
        if (r == ApplicationExitInfo.REASON_SIGNALED && status == 9) return "Killed: SIGKILL (often low memory)";
        switch (r) {
            case ApplicationExitInfo.REASON_ANR: return "ANR (app froze)";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Native crash";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "Killed: low memory";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "Killed: excessive resource use";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "Initialization failure";
            default: return null;
        }
    }

    /** The diagnostics lines from the minute before this exit (what was playing, memory, errors): the system's report alone
     *  says only "killed", which left low-memory kills unexplained. */
    private static String logBefore(long at) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US);
        StringBuilder out = new StringBuilder();
        String[] lines = DiagLog.text().split("\n");
        int n = 0;
        for (int i = lines.length - 1; i >= 0 && n < 40; i--) {
            String l = lines[i];
            if (l.length() < 19) continue;
            try { long t = f.parse(l.substring(0, 19)).getTime(); if (t > at + 1000 || t < at - 60_000L) continue; } catch (Exception ex) { continue; }
            out.insert(0, l + "\n"); n++;
        }
        if (out.length() > 6000) out.delete(0, out.length() - 6000); // keep the report's header and trace inside the upload limit
        return n == 0 ? "" : "\n-- log before the exit --\n" + out;
    }

    @android.annotation.TargetApi(30)
    private static String trace(ApplicationExitInfo e) {
        try (InputStream in = e.getTraceInputStream()) {
            if (in == null) return "";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0 && out.size() < 200_000) out.write(b, 0, n);
            String s = out.toString("UTF-8");
            return s.length() > 40_000 ? s.substring(0, 40_000) : s; // the main thread's stack is at the top
        } catch (Exception x) { return "trace: " + x; }
    }
}
