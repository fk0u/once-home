package tech.kousozo.tahoetv

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tech.kousozo.tahoetv.core.I18n
import java.util.concurrent.Executors

/** The phone as a plain Bluetooth keyboard and mouse: works on any TV, in any app, with no Wi-Fi and without ONCE taking part.
 *  Android gives this role only to the app in front, so it lives exactly as long as its page. Android 9 and up, and not every maker leaves it in. */
@androidx.annotation.RequiresApi(28) // the class alone stops Android 8
@SuppressLint("MissingPermission") // BtRemotePage asks before it makes one
private class BtRemote(private val c: Context, private val onChange: (BtRemote) -> Unit) {
    enum class State { STARTING, READY, CONNECTING, CONNECTED, UNSUPPORTED }
    @Volatile var state = State.STARTING; private set
    @Volatile var tv: BluetoothDevice? = null; private set
    private val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter
    private var hid: BluetoothHidDevice? = null
    private val work = Executors.newSingleThreadExecutor()
    @Volatile private var closed = false
    private var held = 0

    private fun set(s: State) { state = s; if (!closed) onChange(this) }

    private val events = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(d: BluetoothDevice?, registered: Boolean) {
            if (closed) return
            if (!registered) { set(State.UNSUPPORTED); return }
            set(State.READY)
            last()?.let(::connect) // the TV it was used with before
        }
        override fun onConnectionStateChanged(d: BluetoothDevice, s: Int) {
            when (s) {
                BluetoothProfile.STATE_CONNECTED -> { tv = d; Sync.prefs(c).edit().putString("bt_tv", d.address).apply(); set(State.CONNECTED) }
                BluetoothProfile.STATE_CONNECTING -> { tv = d; set(State.CONNECTING) }
                BluetoothProfile.STATE_DISCONNECTED -> if (tv == null || tv == d) { tv = null; if (state != State.UNSUPPORTED) set(State.READY) }
            }
        }
        override fun onGetReport(d: BluetoothDevice, type: Byte, id: Byte, size: Int) { hid?.replyReport(d, type, id, ByteArray(if (id.toInt() == KEYS) 8 else if (id.toInt() == MOUSE) 4 else 2)) }
    }

    fun start() {
        val ok = adapter != null && Build.VERSION.SDK_INT >= 28 && adapter.getProfileProxy(c, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                val h = proxy as BluetoothHidDevice
                if (closed) { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, h); return }
                hid = h
                val sdp = BluetoothHidDeviceAppSdpSettings("ONCE Remote", "ONCE", "ONCE", BluetoothHidDevice.SUBCLASS1_COMBO, MAP)
                if (!h.registerApp(sdp, null, null, work, events)) set(State.UNSUPPORTED)
            }
            override fun onServiceDisconnected(p: Int) { hid = null; set(State.UNSUPPORTED) }
        }, BluetoothProfile.HID_DEVICE)
        if (!ok) set(State.UNSUPPORTED)
    }

    /** Paired devices that can be a TV, the last one used first. */
    fun paired(): List<BluetoothDevice> = adapter?.bondedDevices.orEmpty().filter {
        it.bluetoothClass?.majorDeviceClass !in setOf(BluetoothClass.Device.Major.PHONE, BluetoothClass.Device.Major.PERIPHERAL, BluetoothClass.Device.Major.WEARABLE, BluetoothClass.Device.Major.HEALTH)
    }.sortedByDescending { it.address == Sync.prefs(c).getString("bt_tv", null) }
    private fun last() = Sync.prefs(c).getString("bt_tv", null)?.let { a -> paired().firstOrNull { it.address == a } }

    fun connect(d: BluetoothDevice) { val h = hid ?: return; tv?.takeIf { it != d }?.let(h::disconnect); tv = d; set(State.CONNECTING); if (!h.connect(d)) { tv = null; set(State.READY) } }

    private fun send(id: Int, vararg b: Int) { val d = tv ?: return; if (state == State.CONNECTED) runCatching { work.execute { hid?.sendReport(d, id, ByteArray(b.size) { b[it].toByte() }) } } }
    fun down(k: String) { KEYBOARD[k]?.let { send(KEYS, 0, 0, it, 0, 0, 0, 0, 0) } ?: MEDIA[k]?.let { send(CONSUMER, it and 0xFF, it shr 8) } }
    fun up(k: String) { if (k in KEYBOARD) send(KEYS, 0, 0, 0, 0, 0, 0, 0, 0) else send(CONSUMER, 0, 0) }
    fun press(k: String) { down(k); up(k) }
    private var fx = 0f; private var fy = 0f; private var fw = 0f
    fun move(dx: Float, dy: Float, wheel: Float) {
        fx += dx; fy += dy; fw += wheel
        val x = fx.toInt().coerceIn(-127, 127); val y = fy.toInt().coerceIn(-127, 127); val w = fw.toInt().coerceIn(-127, 127)
        if (x == 0 && y == 0 && w == 0) return
        fx -= x; fy -= y; fw -= w; send(MOUSE, held, x, y, w)
    }
    fun button(b: Int, on: Boolean) { if (b == 3) { if (on) press("back"); return }; held = if (on) held or (1 shl b) else held and (1 shl b).inv(); send(MOUSE, held, 0, 0, 0) }

    fun close() {
        closed = true
        val h = hid; hid = null
        runCatching { tv?.let { h?.disconnect(it) }; h?.unregisterApp(); adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, h) }
        work.shutdown()
    }

    companion object {
        const val KEYS = 1; const val CONSUMER = 2; const val MOUSE = 3
        val KEYBOARD = mapOf("ok" to 0x28, "right" to 0x4F, "left" to 0x50, "down" to 0x51, "up" to 0x52)
        /** Consumer page: Android turns "AC Home" and "AC Back" into its own Home and Back. */
        val MEDIA = mapOf("home" to 0x223, "back" to 0x224, "menu" to 0x40, "vol_up" to 0xE9, "vol_down" to 0xEA, "mute" to 0xE2, "play_pause" to 0xCD, "rewind" to 0xB4, "ffwd" to 0xB3, "power" to 0x30)
        private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        val MAP = b(
            0x05, 1, 0x09, 6, 0xA1, 1, 0x85, KEYS, 0x05, 7, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0, 0x25, 1, 0x75, 1, 0x95, 8, 0x81, 2, 0x95, 1, 0x75, 8, 0x81, 1,
            0x95, 6, 0x75, 8, 0x15, 0, 0x25, 0x65, 0x05, 7, 0x19, 0, 0x29, 0x65, 0x81, 0, 0xC0,
            0x05, 0x0C, 0x09, 1, 0xA1, 1, 0x85, CONSUMER, 0x15, 0, 0x26, 0xFF, 3, 0x19, 0, 0x2A, 0xFF, 3, 0x75, 16, 0x95, 1, 0x81, 0, 0xC0,
            0x05, 1, 0x09, 2, 0xA1, 1, 0x85, MOUSE, 0x09, 1, 0xA1, 0, 0x05, 9, 0x19, 1, 0x29, 3, 0x15, 0, 0x25, 1, 0x95, 3, 0x75, 1, 0x81, 2, 0x95, 1, 0x75, 5, 0x81, 3,
            0x05, 1, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38, 0x15, 0x81, 0x25, 0x7F, 0x75, 8, 0x95, 3, 0x81, 6, 0xC0, 0xC0)
    }
}

/** The remote for when the Wi-Fi is down. */
@SuppressLint("MissingPermission")
@Composable
fun BtRemotePage() {
    if (Build.VERSION.SDK_INT >= 28) BtPage()
    else PageScaffold(I18n.get(PhoneRegion.language, "bt.title"), I18n.get(PhoneRegion.language, "bt.sub")) { Note(I18n.get(PhoneRegion.language, "bt.unsupported"), Icons.Rounded.Info) }
}

@androidx.annotation.RequiresApi(28)
@Composable
private fun BtPage() {
    val c = LocalContext.current; val lang = PhoneRegion.language
    fun t(k: String, vararg a: Any) = I18n.get(lang, k, *a)
    val need = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE) else emptyArray()
    fun has() = need.all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    val adapter = remember { c.getSystemService(BluetoothManager::class.java)?.adapter }
    var allowed by remember { mutableStateOf(has()) }
    var on by remember { mutableStateOf(adapter?.isEnabled == true) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = has() }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { on = adapter?.isEnabled == true }
    val visible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var tick by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    val bt = remember(allowed, on, round) { if (allowed && on) BtRemote(c) { main.post { tick++ } } else null }
    DisposableEffect(bt) { bt?.start(); onDispose { bt?.close() } }
    // pairing starts on the TV: its Bluetooth screen finds this phone, and the new pair shows up here by itself
    DisposableEffect(Unit) {
        val r = object : android.content.BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { on = adapter?.isEnabled == true; tick++ } }
        c.registerReceiver(r, android.content.IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED).apply { addAction(BluetoothAdapter.ACTION_STATE_CHANGED) })
        onDispose { c.unregisterReceiver(r); main.removeCallbacksAndMessages(null) }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val state = remember(tick, bt) { bt?.state }
    PageScaffold(t("bt.title"), t("bt.sub")) {
        when {
            adapter == null || state == BtRemote.State.UNSUPPORTED -> {
                Note(t("bt.unsupported"), Icons.Rounded.Info)
                if (bt != null) PrimaryButton(t("common.retry"), icon = Icons.Rounded.Refresh) { round++ }
            }
            !allowed -> { Note(t("bt.permission"), Icons.Rounded.Bluetooth); PrimaryButton(t("bt.allow")) { ask.launch(need) } }
            !on -> { Note(t("bt.off"), Icons.Rounded.BluetoothDisabled); PrimaryButton(t("bt.turn_on")) { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } }
            bt != null && state == BtRemote.State.CONNECTED -> Controls(bt)
            bt != null -> {
                val list = remember(tick) { bt.paired() }
                if (state == BtRemote.State.CONNECTING) Text(t("bt.connecting", bt.tv?.name ?: "TV"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = TypeScale.Body, color = Tahoe.Dim)
                if (list.isNotEmpty()) MenuGroup(t("bt.paired")) { list.forEach { d -> MenuRow(Icons.Rounded.Tv, d.name ?: d.address) { bt.connect(d) } } }
                Note(t("bt.how"), Icons.Rounded.Info)
                PrimaryButton(t("bt.visible"), icon = Icons.Rounded.Bluetooth) { visible.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 180)) }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@androidx.annotation.RequiresApi(28)
@Composable
private fun Controls(bt: BtRemote) {
    val lang = PhoneRegion.language
    fun t(k: String) = I18n.get(lang, k)
    var pointer by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Tahoe.Surface).border(1.dp, Tahoe.Stroke, RoundedCornerShape(28.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(bt.tv?.name ?: "TV", fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
        if (pointer) Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(28.dp)).background(Tahoe.Glass).semantics { contentDescription = t("pad.hint") }
            .trackpad(bt, bt::move, bt::button))
        else DPad(bt::press, bt::down, bt::up)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LabeledKey(Icons.AutoMirrored.Rounded.ArrowBack, t("common.back")) { bt.press("back") }
            LabeledKey(Icons.Rounded.Home, t("nav.home")) { bt.press("home") }
            LabeledKey(Icons.Rounded.PlayArrow, t("remote.play_pause")) { bt.press("play_pause") }
            LabeledKey(if (pointer) Icons.Rounded.Gamepad else Icons.Rounded.Mouse, t(if (pointer) "remote.swipe_off" else "pad.mouse")) { pointer = !pointer }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundKey(Icons.Rounded.PowerSettingsNew, t("remote.standby"), 48.dp) { bt.press("power") }
            PillRocker("VOL", Icons.Rounded.Remove, Icons.Rounded.Add, { bt.press("vol_down") }, { bt.press("vol_up") }, Modifier.weight(1f))
            RoundKey(Icons.AutoMirrored.Rounded.VolumeOff, t("remote.mute_label"), 48.dp) { bt.press("mute") }
        }
    }
    Text(t("bt.keep_open"), fontSize = TypeScale.Label, color = Tahoe.Dim)
}
