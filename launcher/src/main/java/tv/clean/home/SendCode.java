package tv.clean.home;

import android.os.SystemClock;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.PhotoTicket;

/** The QR code and the short code that open the page which shows photos and videos here ({@link SendSession}), kept fresh while their
 *  screen is open: the code changes when it is used, guessed at too often, or old. */
final class SendCode implements Runnable {
    private final View host;
    private final Get<Companion> server;
    private final ImageView qr;
    private final TextView code;
    private long made;

    SendCode(View host, Get<Companion> server, ImageView qr, TextView code) { this.host = host; this.server = server; this.qr = qr; this.code = code; }

    static String address() { return Companion.ip() + ":" + Companion.PORT + "/send"; }

    void issue() {
        Companion c = server.get();
        if (c == null) return;
        made = SystemClock.elapsedRealtime();
        c.sendGuard.newCode();
        qr.setImageBitmap(ConnectSheets.Pair.qr(c.sendUrl(), 512));
        run();
    }

    @Override public void run() {
        host.removeCallbacks(this);
        Companion c = server.get();
        if (c == null) return;
        if (SystemClock.elapsedRealtime() - made > PhotoTicket.TTL_MS - 5000) { issue(); return; }
        String now = c.sendGuard.current();
        if (!now.contentEquals(code.getText())) code.setText(now);
        host.postDelayed(this, 1000);
    }

    /** The screen closes: the codes stop working, a page that is open stays. */
    void stop() { host.removeCallbacks(this); Companion c = server.get(); if (c != null) c.sendTicket.revoke(); }
}
