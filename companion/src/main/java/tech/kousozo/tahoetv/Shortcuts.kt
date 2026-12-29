package tech.kousozo.tahoetv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.TvLink

/** The ways to the TV that skip opening the app and looking for the right tab: a long press on the icon, a quick-settings
 *  tile, and a remote on the home screen. */
object Shortcuts {
    private const val GO = "go"
    fun intent(c: Context, go: String): Intent = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(GO, go)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Only these screens: the activity is exported, so any app may ask. */
    fun open(i: Intent?) {
        when (i?.getStringExtra(GO)) {
            "remote" -> Nav.remote()
            "live" -> Nav.category(null)
            "findremote", "showtv", "mirror" -> { Nav.remote(); Nav.page = i.getStringExtra(GO) }
        }
        i?.removeExtra(GO)
    }

    /** The menu on a long press of the app's icon, in the app's own language. */
    fun publish(c: Context) = runCatching {
        val lang = PhoneRegion.language
        val m = c.getSystemService(ShortcutManager::class.java) ?: return@runCatching
        m.dynamicShortcuts = listOf(
            Triple("remote", "nav.remote", R.drawable.sc_remote), Triple("findremote", "findremote.title", R.drawable.sc_find),
            Triple("showtv", "show.title", R.drawable.sc_show), Triple("live", "nav.live", R.drawable.sc_live),
        ).take(m.maxShortcutCountPerActivity).mapIndexed { n, (id, label, icon) ->
            ShortcutInfo.Builder(c, id).setShortLabel(I18n.get(lang, label)).setIcon(Icon.createWithResource(c, icon)).setRank(n).setIntent(intent(c, id)).build()
        }
        RemoteWidget.redraw(c)
    }

    fun requestTile(c: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        c.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(ComponentName(c, RemoteTile::class.java),
            I18n.get(PhoneRegion.language, "nav.remote"), Icon.createWithResource(c, R.drawable.sc_remote), c.mainExecutor) {}
    }

    fun canPinWidget(c: Context) = AppWidgetManager.getInstance(c).isRequestPinAppWidgetSupported
    fun pinWidget(c: Context) { AppWidgetManager.getInstance(c).requestPinAppWidget(ComponentName(c, RemoteWidget::class.java), null, null) }
}

/** Quick settings → Remote. */
class RemoteTile : TileService() {
    override fun onStartListening() {
        PhoneRegion.load(this)
        qsTile?.apply { label = "ONCE"; if (Build.VERSION.SDK_INT >= 29) subtitle = Sync.devices(this@RemoteTile).active()?.name ?: I18n.get(PhoneRegion.language, "nav.remote"); state = Tile.STATE_ACTIVE; updateTile() }
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val i = Shortcuts.intent(this, "remote")
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 71, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}

/** A small remote on the phone's home screen. Every button is one message to the TV; nothing runs in between. */
class RemoteWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { PhoneRegion.load(c); ids.forEach { m.updateAppWidget(it, views(c)) } }

    override fun onReceive(c: Context, i: Intent) {
        if (i.action != KEY) { super.onReceive(c, i); return }
        val key = i.getStringExtra("k") ?: return
        val dev = Sync.devices(c).active() ?: run { c.startActivity(Shortcuts.intent(c, "remote")); return }
        val done = goAsync()
        Thread {
            runCatching {
                val link = TvLink.shared(dev.host, dev.token)
                when (key) { "vol_up" -> link.volume(1); "vol_down" -> link.volume(-1); "power" -> link.power(); else -> link.key(key) }
                Thread.sleep(2500) // the first press has to connect; the message waits in the link until then
            }
            done.finish()
        }.start()
    }

    companion object {
        private const val KEY = "tech.kousozo.tahoetv.WIDGET_KEY"
        private val KEYS = listOf(R.id.w_power to "power", R.id.w_up to "up", R.id.w_vol_up to "vol_up", R.id.w_left to "left", R.id.w_ok to "ok", R.id.w_right to "right",
            R.id.w_back to "back", R.id.w_down to "down", R.id.w_vol_down to "vol_down", R.id.w_home to "home")

        private fun views(c: Context) = RemoteViews(c.packageName, R.layout.widget_remote).apply {
            KEYS.forEachIndexed { n, (id, k) ->
                setOnClickPendingIntent(id, PendingIntent.getBroadcast(c, 100 + n, Intent(c, RemoteWidget::class.java).setAction(KEY).putExtra("k", k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            setTextViewText(R.id.w_name, Sync.devices(c).active()?.name?.ifBlank { "ONCE" } ?: "ONCE")
            setOnClickPendingIntent(R.id.w_name, PendingIntent.getActivity(c, 90, Shortcuts.intent(c, "remote"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        fun redraw(c: Context) { val m = AppWidgetManager.getInstance(c) ?: return; val me = ComponentName(c, RemoteWidget::class.java); if (m.getAppWidgetIds(me).isNotEmpty()) m.updateAppWidget(me, views(c)) }
    }
}

/** The phone makes itself heard: the TV asks for it ("Ring my phone"), or the lost remote was found. */
object Ring {
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private const val ID = 7411

    /** Up to 30 s, on the alarm volume so silent mode does not hide it. */
    fun start(c: Context) = main.post {
        stop(c)
        val app = c.applicationContext
        val lang = PhoneRegion.language
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                isLooping = true; prepare(); start()
            }
        }.onFailure { android.util.Log.w("ONCE", "ring", it) }
        buzz(app, longArrayOf(0, 600, 400), 0)
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("ring", I18n.get(lang, "findremote.ring_phone"), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
            val stop = PendingIntent.getBroadcast(app, 72, Intent(app, RingStop::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(ID, Notification.Builder(app, "ring").setSmallIcon(R.drawable.ic_launcher_mono).setContentTitle(I18n.get(lang, "findremote.ringing"))
                .setContentIntent(stop).setDeleteIntent(stop).setAutoCancel(true).setTimeoutAfter(30_000)
                .addAction(Notification.Action.Builder(null as Icon?, I18n.get(lang, "findremote.ring_stop"), stop).build()).build())
        }
        main.postDelayed(over, 30_000)
    }

    private val over = Runnable { silence() }
    private fun silence() { player?.let { runCatching { it.stop() }; it.release() }; player = null; vib?.cancel(); vib = null }
    fun stop(c: Context) { main.removeCallbacks(over); silence(); runCatching { c.getSystemService(NotificationManager::class.java).cancel(ID) } }

    private var vib: Vibrator? = null
    private fun buzz(c: Context, pattern: LongArray, repeat: Int) = runCatching {
        @Suppress("DEPRECATION") val v = c.getSystemService(Vibrator::class.java)
        if (repeat >= 0) vib = v
        v.vibrate(VibrationEffect.createWaveform(pattern, repeat))
    }

    /** A short, clear signal: the remote just sent a key. */
    fun chime(c: Context) {
        buzz(c, longArrayOf(0, 120, 80, 120, 80, 400), -1)
        runCatching {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 90)
            tg.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500)
            main.postDelayed({ tg.release() }, 1800)
        }
    }
}

class RingStop : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Ring.stop(c) }
