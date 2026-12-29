package tv.clean.home;

import android.Manifest;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.Formatter;
import android.util.DisplayMetrics;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.kousozo.tahoetv.core.I18n;

/** Phase F: Wi-Fi, Bluetooth and the device screens inside ONCE Settings, over the APIs a launcher may use.
 *  What Android keeps for itself (typing a Wi-Fi password, Android 10+ connecting) opens the system screen instead.
 *  One instance lives as long as the Settings sheet; [stop] unregisters the receiver. */
final class DeviceSettings {
    interface Rows {
        void link(String title, String sub, Runnable go);
        void refresh(); // rebuild the current section, keeping focus
        Home home();
        String lang();
    }

    private final Rows p;
    private final Home h;
    private final String lang;
    private final WifiManager wifi;
    private final BluetoothAdapter bt;
    private final Map<String, BluetoothDevice> found = new LinkedHashMap<>();
    private boolean scanningBt, wifiScanAsked;
    private String pairing, forgetArmed; // forgetArmed: the device whose first OK asked to forget it
    private BroadcastReceiver receiver;

    DeviceSettings(Rows rows) {
        p = rows; h = rows.home(); lang = rows.lang();
        wifi = (WifiManager) h.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        bt = BluetoothAdapter.getDefaultAdapter();
    }

    private String t(String key, Object... a) { return I18n.get(lang, key, a); }

    private void listen() {
        if (receiver != null) return;
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d != null && name(d) != null && d.getBondState() != BluetoothDevice.BOND_BONDED) found.put(d.getAddress(), d);
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) scanningBt = false;
                else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)) {
                    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d != null && d.getBondState() != BluetoothDevice.BOND_BONDING && d.getAddress().equals(pairing)) pairing = null;
                    if (d != null && d.getBondState() == BluetoothDevice.BOND_BONDED) found.remove(d.getAddress());
                }
                p.refresh();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(AudioManager.ACTION_HEADSET_PLUG);
        h.registerReceiver(receiver, f);
    }

    void stop() {
        if (receiver != null) { try { h.unregisterReceiver(receiver); } catch (RuntimeException ignored) {} receiver = null; }
        if (bt != null && scanningBt) { try { bt.cancelDiscovery(); } catch (SecurityException ignored) {} }
        stopped = true;
        if (bt != null && a2dp != null) { try { bt.closeProfileProxy(BluetoothProfile.A2DP, a2dp); } catch (RuntimeException ignored) {} a2dp = null; }
    }

    // ------------------------------------------------------------------ audio output

    private BluetoothA2dp a2dp;
    private boolean a2dpAsked, stopped;

    /** Where the sound goes: the TV over HDMI, a cable in the AUX jack, or a paired Bluetooth speaker. Android routes to
     *  the newest output by itself, so choosing one connects that speaker or disconnects the Bluetooth ones. */
    @SuppressWarnings("MissingPermission")
    void audioOutputs() {
        listen();
        AudioManager am = (AudioManager) h.getSystemService(Context.AUDIO_SERVICE);
        boolean aux = false;
        if (am != null) for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int ty = d.getType();
            if (ty == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || ty == AudioDeviceInfo.TYPE_WIRED_HEADSET || ty == AudioDeviceInfo.TYPE_LINE_ANALOG
                    || ty == AudioDeviceInfo.TYPE_LINE_DIGITAL || ty == AudioDeviceInfo.TYPE_AUX_LINE) aux = true;
        }
        boolean btOk = bt != null && (Build.VERSION.SDK_INT < 31 || has(Manifest.permission.BLUETOOTH_CONNECT)); // isEnabled() and the proxy need it on 12+
        if (btOk && a2dp == null && !a2dpAsked) {
            a2dpAsked = true;
            try {
                a2dpAsked = bt.getProfileProxy(h, new BluetoothProfile.ServiceListener() {
                    @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        if (stopped) { try { bt.closeProfileProxy(BluetoothProfile.A2DP, proxy); } catch (RuntimeException ignored) {} return; } // the sheet closed first
                        a2dp = (BluetoothA2dp) proxy; p.refresh();
                    }
                    @Override public void onServiceDisconnected(int profile) { a2dp = null; }
                }, BluetoothProfile.A2DP);
            } catch (SecurityException e) { a2dpAsked = false; }
        }
        List<BluetoothDevice> on = new ArrayList<>();
        if (a2dp != null) try { on.addAll(a2dp.getConnectedDevices()); } catch (SecurityException ignored) {}
        boolean btOn = !on.isEmpty();
        p.link(t("audio.tv"), aux ? t("audio.aux_first") : !btOn ? t("audio.active") : t("audio.choose"), () -> { disconnect(on); p.refresh(); });
        if (aux) p.link(t("audio.aux"), !btOn ? t("audio.active") : t("audio.choose"), () -> { disconnect(on); p.refresh(); });
        if (btOk) {
            try {
                if (bt.isEnabled()) for (BluetoothDevice d : bt.getBondedDevices()) {
                    if (!isAudio(d)) continue;
                    boolean c = on.contains(d);
                    p.link(nameOr(d), c ? t("audio.active") : t("audio.choose"), () -> { if (!c) { disconnect(on); connect(d); } p.refresh(); });
                }
            } catch (SecurityException ignored) {}
        }
        p.link(t("audio.scan"), "", () -> { h.closeSheet(); h.openSheet(new Sheets.Popup(h, Sheets.Popup.BT)); });
    }

    private static boolean isAudio(BluetoothDevice d) {
        BluetoothClass c = d.getBluetoothClass();
        return c != null && (c.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO || c.hasService(BluetoothClass.Service.AUDIO));
    }

    /** Hidden A2DP calls (no public API on Android 9); the system Bluetooth screen is the fallback. */
    private void connect(BluetoothDevice d) {
        try { BluetoothA2dp.class.getMethod("connect", BluetoothDevice.class).invoke(a2dp, d); }
        catch (Exception e) { h.start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
    }

    private void disconnect(List<BluetoothDevice> ds) {
        for (BluetoothDevice d : ds) {
            try { BluetoothA2dp.class.getMethod("disconnect", BluetoothDevice.class).invoke(a2dp, d); }
            catch (Exception e) { h.start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return; }
        }
    }

    private boolean has(String perm) { return h.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }

    /** Scanning nearby networks/devices needs location (Android 9–11) or the Bluetooth scan grants (12+). */
    private boolean askScanPermission() {
        List<String> need = new ArrayList<>();
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= 31) {
            if (!has(Manifest.permission.BLUETOOTH_SCAN)) need.add(Manifest.permission.BLUETOOTH_SCAN);
            if (!has(Manifest.permission.BLUETOOTH_CONNECT)) need.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (need.isEmpty()) return false;
        p.link(t("dev.need_location"), "", () -> h.requestPermissions(need.toArray(new String[0]), 902));
        return true;
    }

    // ------------------------------------------------------------------ Wi-Fi

    @SuppressWarnings("deprecation")
    void wifi() {
        listen();
        if (wifi == null) { more(Settings.ACTION_WIFI_SETTINGS, "wifi.more"); return; }
        if (!wifi.isWifiEnabled()) {
            p.link(t("wifi.off"), t("wifi.turn_on"), () -> {
                if (Build.VERSION.SDK_INT >= 29) h.start(new Intent(Settings.Panel.ACTION_WIFI));
                else wifi.setWifiEnabled(true);
            });
            more(Settings.ACTION_WIFI_SETTINGS, "wifi.more");
            return;
        }
        WifiInfo cur = wifi.getConnectionInfo();
        String curSsid = cur == null ? null : unquote(cur.getSSID());
        if (curSsid != null && !curSsid.isEmpty() && !"<unknown ssid>".equals(curSsid))
            p.link(curSsid, t("wifi.connected") + " · " + t("wifi.signal", WifiManager.calculateSignalLevel(cur.getRssi(), 101)), () -> h.start(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        if (!askScanPermission()) {
            if (!wifiScanAsked) { wifiScanAsked = true; try { wifi.startScan(); } catch (RuntimeException ignored) {} }
            List<ScanResult> res;
            try { res = wifi.getScanResults(); } catch (SecurityException e) { res = new ArrayList<>(); }
            Map<String, ScanResult> best = new LinkedHashMap<>(); // strongest access point per network name
            for (ScanResult r : res) {
                if (r.SSID == null || r.SSID.isEmpty() || r.SSID.equals(curSsid)) continue;
                ScanResult b = best.get(r.SSID);
                if (b == null || r.level > b.level) best.put(r.SSID, r);
            }
            List<ScanResult> list = new ArrayList<>(best.values());
            list.sort((a, b) -> b.level - a.level);
            if (list.isEmpty()) p.link(t("wifi.scanning"), "", () -> { try { wifi.startScan(); } catch (RuntimeException ignored) {} });
            List<WifiConfiguration> saved = savedNetworks();
            for (int i = 0; i < Math.min(12, list.size()); i++) {
                ScanResult r = list.get(i);
                boolean secured = r.capabilities != null && (r.capabilities.contains("WEP") || r.capabilities.contains("PSK") || r.capabilities.contains("EAP") || r.capabilities.contains("SAE"));
                WifiConfiguration known = null;
                for (WifiConfiguration c : saved) if (r.SSID.equals(unquote(c.SSID))) known = c;
                String sub = (known != null ? t("wifi.saved") : secured ? t("wifi.secured") : t("wifi.open")) + " · " + t("wifi.signal", WifiManager.calculateSignalLevel(r.level, 101));
                final WifiConfiguration k = known;
                p.link(r.SSID, sub, () -> connect(r, k, secured));
            }
        }
        more(Settings.ACTION_WIFI_SETTINGS, "wifi.more");
    }

    @SuppressWarnings("deprecation")
    private List<WifiConfiguration> savedNetworks() {
        if (Build.VERSION.SDK_INT >= 29) return new ArrayList<>(); // not readable by apps any more
        try { List<WifiConfiguration> l = wifi.getConfiguredNetworks(); return l == null ? new ArrayList<>() : l; }
        catch (SecurityException e) { return new ArrayList<>(); }
    }

    /** Android 9: join saved or open networks directly; a new secured network needs its password, typed in the system screen. */
    @SuppressWarnings("deprecation")
    private void connect(ScanResult r, WifiConfiguration known, boolean secured) {
        if (Build.VERSION.SDK_INT >= 29) { h.start(new Intent(Settings.Panel.ACTION_WIFI)); return; }
        try {
            int id = -1;
            if (known != null) id = known.networkId;
            else if (!secured) {
                WifiConfiguration c = new WifiConfiguration();
                c.SSID = "\"" + r.SSID + "\"";
                c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
                id = wifi.addNetwork(c);
            }
            if (id < 0) { h.start(new Intent(Settings.ACTION_WIFI_SETTINGS)); return; }
            wifi.disconnect(); wifi.enableNetwork(id, true); wifi.reconnect();
            android.widget.Toast.makeText(h, t("wifi.connecting"), android.widget.Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) { h.start(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
    }

    private static String unquote(String s) {
        if (s == null) return null;
        return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
    }

    // ------------------------------------------------------------------ Bluetooth

    @SuppressWarnings("MissingPermission")
    void bluetooth() {
        listen();
        if (bt == null) { more(Settings.ACTION_BLUETOOTH_SETTINGS, "bt.more"); return; }
        if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) { askScanPermission(); more(Settings.ACTION_BLUETOOTH_SETTINGS, "bt.more"); return; }
        if (!bt.isEnabled()) {
            p.link(t("bt.off"), t("bt.turn_on"), () -> {
                if (Build.VERSION.SDK_INT >= 33) h.start(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                else bt.enable();
            });
            more(Settings.ACTION_BLUETOOTH_SETTINGS, "bt.more");
            return;
        }
        for (BluetoothDevice d : bt.getBondedDevices()) {
            int battery = battery(d);
            boolean armed = d.getAddress().equals(forgetArmed);
            String sub = t("bt.paired") + (battery >= 0 ? " · " + t("bt.battery", battery) : "") + " · " + t(armed ? "bt.forget_confirm" : "bt.forget");
            // two OKs to forget: one stray press must never unpair the remote you are holding
            p.link(nameOr(d), sub, () -> {
                if (armed) { forgetArmed = null; forget(d); }
                else { forgetArmed = d.getAddress(); h.ui.postDelayed(() -> { if (d.getAddress().equals(forgetArmed)) { forgetArmed = null; p.refresh(); } }, 4000); }
                p.refresh();
            });
        }
        if (!askScanPermission()) {
            p.link(scanningBt ? t("bt.scanning") : t("bt.scan"), "", () -> {
                if (scanningBt) return;
                found.clear();
                scanningBt = bt.startDiscovery();
                p.refresh();
            });
            for (BluetoothDevice d : found.values()) {
                boolean busy = d.getAddress().equals(pairing);
                p.link(nameOr(d), t("bt.found") + " · " + (busy ? t("bt.pairing") : t("bt.pair")), () -> {
                    if (pairing != null) return;
                    if (scanningBt) { bt.cancelDiscovery(); scanningBt = false; } // discovery slows pairing down
                    if (d.createBond()) pairing = d.getAddress();
                    p.refresh();
                });
            }
        }
        more(Settings.ACTION_BLUETOOTH_SETTINGS, "bt.more");
    }

    @SuppressWarnings("MissingPermission")
    private static String name(BluetoothDevice d) { try { return d.getName(); } catch (SecurityException e) { return null; } }
    private static String nameOr(BluetoothDevice d) { String n = name(d); return n == null || n.isEmpty() ? d.getAddress() : n; }

    /** Hidden API (Android 8.1+): battery level reported by the device, -1 when unknown. */
    static int battery(BluetoothDevice d) {
        try { return (int) BluetoothDevice.class.getMethod("getBatteryLevel").invoke(d); } catch (Exception e) { return -1; }
    }

    /** Hidden API: unpair. There is no public call; the system screen is the fallback. */
    private void forget(BluetoothDevice d) {
        try { BluetoothDevice.class.getMethod("removeBond").invoke(d); }
        catch (Exception e) { h.start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
    }

    // ------------------------------------------------------------------ display, sound, date & time, storage

    void display() {
        DisplayMetrics m = new DisplayMetrics();
        h.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        float hz = h.getWindowManager().getDefaultDisplay().getRefreshRate();
        p.link(t("dev.resolution"), m.widthPixels + " × " + m.heightPixels + " · " + Math.round(hz) + " Hz", () -> h.start(new Intent(Settings.ACTION_DISPLAY_SETTINGS)));
        more(Settings.ACTION_DISPLAY_SETTINGS, "dev.display_more");
    }

    void sound() {
        AudioManager am = (AudioManager) h.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int pct = Math.round(100f * am.getStreamVolume(AudioManager.STREAM_MUSIC) / max);
            p.link(t("dev.volume"), t("dev.volume_sub", pct), () -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI));
        }
        more(Settings.ACTION_SOUND_SETTINGS, "dev.sound_more");
    }

    void device() {
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.LONG, java.text.DateFormat.SHORT, new java.util.Locale(lang));
        p.link(t("dev.date"), df.format(new java.util.Date()), () -> h.start(new Intent(Settings.ACTION_DATE_SETTINGS)));
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            p.link(t("dev.storage"), t("dev.storage_free", Formatter.formatShortFileSize(h, fs.getAvailableBytes()), Formatter.formatShortFileSize(h, fs.getTotalBytes())),
                    () -> h.start(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));
        } catch (RuntimeException ignored) {}
        p.link(t("rk.title"), t("rk.open_sub"), () -> h.openSheet(new RemoteSheet(h)));
    }

    private void more(String action, String key) { p.link(t(key), "", () -> h.start(new Intent(action))); }
}
