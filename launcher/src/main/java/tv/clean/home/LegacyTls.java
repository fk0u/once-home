package tv.clean.home;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Android 6–7.0 set-top boxes don't trust Let's Encrypt's ISRG roots, and ignore network_security_config (Android 7+),
 * so every HTTPS call to once.kousozo.tech (and many stream hosts) failed with "Trust anchor not found".
 * On those versions only: trust the system store plus the bundled ISRG Root X1/X2, for every HttpsURLConnection
 * (Media3's DefaultHttpDataSource included). Runs as a provider so it is in place before any activity or service.
 */
public final class LegacyTls extends ContentProvider {

    @Override public boolean onCreate() {
        if (Build.VERSION.SDK_INT <= 24) install(getContext());
        Ui.applyTheme(getContext()); // process start: Live and other screens opened without Home still get the look's tokens
        ((android.app.Application) getContext().getApplicationContext()).registerActivityLifecycleCallbacks(new Ui.Sides());
        return true;
    }

    static void install(Context c) {
        try {
            X509TrustManager system = trustManager(null);
            KeyStore extra = KeyStore.getInstance(KeyStore.getDefaultType());
            extra.load(null, null);
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            int[] roots = { R.raw.isrg_root_x1, R.raw.isrg_root_x2 };
            for (int i = 0; i < roots.length; i++) {
                try (InputStream in = c.getResources().openRawResource(roots[i])) { extra.setCertificateEntry("isrg" + i, cf.generateCertificate(in)); }
            }
            X509TrustManager bundled = trustManager(extra);
            X509TrustManager both = new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] chain, String auth) throws CertificateException { system.checkClientTrusted(chain, auth); }
                @Override public void checkServerTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                    try { system.checkServerTrusted(chain, auth); }
                    catch (CertificateException e) { bundled.checkServerTrusted(chain, auth); } // still a full chain check, just more roots
                }
                @Override public X509Certificate[] getAcceptedIssuers() { return system.getAcceptedIssuers(); }
            };
            SSLContext ssl = SSLContext.getInstance("TLS");
            ssl.init(null, new TrustManager[] { both }, null);
            HttpsURLConnection.setDefaultSSLSocketFactory(ssl.getSocketFactory());
            SSLContext.setDefault(ssl);
        } catch (Exception e) {
            tech.kousozo.tahoetv.core.DiagLog.add("error", "legacy TLS: " + e);
        }
    }

    private static X509TrustManager trustManager(KeyStore ks) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(ks);
        for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager) return (X509TrustManager) t;
        throw new IllegalStateException("no X509TrustManager");
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
