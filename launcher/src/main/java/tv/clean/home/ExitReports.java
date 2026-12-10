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
                long seen = p.getLong("exit_seen", 0), newest = seen;
                List<ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(null, 0, 5);
                for (ApplicationExitInfo e : list) {
                    if (e.getTimestamp() <= seen) continue;
                    newest = Math.max(newest, e.getTimestamp());
                    String why = reason(e.getReason());
                    if (why == null) continue; // normal exits, user stops, updates
                    String msg = why + " · " + e.getProcessName() + " · " + String.valueOf(e.getDescription());
                    String log = msg + "\nimportance=" + e.getImportance() + " pss=" + e.getPss() + "kB rss=" + e.getRss() + "kB\n" + trace(e);
                    ControlPlane.sendReport(profile, "crash", msg, log);
                }
                if (newest > seen) p.edit().putLong("exit_seen", newest).apply();
            } catch (Throwable t) {
                tech.kousozo.tahoetv.core.DiagLog.add("error", "exit reports: " + t);
            }
        }, "once-exit-report").start();
    }

    private static String reason(int r) {
        switch (r) {
            case ApplicationExitInfo.REASON_ANR: return "ANR (app froze)";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Native crash";
            case ApplicationExitInfo.REASON_CRASH: return "Crash";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "Killed: low memory";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "Killed: excessive resource use";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "Initialization failure";
            default: return null;
        }
    }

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
