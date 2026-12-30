package tv.clean.home;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** ONCE Live as an app of its own in the TV's app list: straight to the picture, without passing ONCE's Home. Any app may
 *  start it, so nothing of the caller's intent is passed on; before the set-up is done it opens the set-up. */
public class LiveApp extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Cfg.p(this);
        boolean ready = TvGuard.isAndroidTv(this) && TvViewer.done(this) && !getSharedPreferences("home", MODE_PRIVATE).getBoolean("must_update", false);
        if (ready) { Ui.applyTheme(this); Logos.init(getCacheDir()); }
        startActivity(new Intent(this, ready ? LiveTv.class : Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
