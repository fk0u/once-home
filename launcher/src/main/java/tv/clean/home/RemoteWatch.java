package tv.clean.home;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.KeyEvent;

import org.json.JSONObject;

import tech.kousozo.tahoetv.core.I18n;

/** What ONCE knows about the physical remote: when it last sent a key (kept across restarts), its battery, and, only while
 *  the search screen is open, how strong its Bluetooth signal is. Nothing runs in the background. */
final class RemoteWatch {
    private RemoteWatch() { }

    static long lastAt; static String lastFrom = "";
    private static long savedAt;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cfg", Context.MODE_PRIVATE); }

    static void load(Context c) {
        if (lastAt != 0) return;
        lastAt = prefs(c).getLong("remote_last_at", 0); lastFrom = prefs(c).getString("remote_last_from", "");
    }

    /** True for a key from a real remote (the phone's keys have no device). Written to disk once a minute at most. */
    static boolean pressed(Context c, KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        InputDevice d = e.getDevice();
        if (d == null || d.isVirtual()) return false;
        long now = System.currentTimeMillis();
        lastAt = now; lastFrom = d.getName() == null ? "" : d.getName();
        if (now - savedAt > 60_000) { savedAt = now; prefs(c).edit().putLong("remote_last_at", now).putString("remote_last_from", lastFrom).apply(); }
        return true;
    }

    private static int batteryTick;

    /** Once an hour: tell the paired phones when the remote's battery runs low, once a day at most. */
    static void minute(Home h) {
        if (++batteryTick % 60 != 5 || h.companion == null || h.companion.pairedCount() == 0) return;
        String n = FindRemote.connectedName();
        int b = FindRemote.battery(h, n);
        if (b < 0 || b > FindRemote.LOW) return;
        long day = System.currentTimeMillis() / 86_400_000L;
        if (prefs(h).getLong("remote_low_day", 0) == day) return;
        prefs(h).edit().putLong("remote_low_day", day).apply();
        String lang = TvViewer.get(h).getLanguage();
        h.companion.pushTvNotification("status", I18n.get(lang, "findremote.low_title"), I18n.get(lang, "findremote.low_body", n, b), "");
    }

    /** Signal of the connected Bluetooth LE remote, read every two seconds between {@link #start} and {@link #stop}. */
    static final class Signal extends BluetoothGattCallback {
        private BluetoothGatt gatt;
        /** Smoothed dBm; 0 = not known (an infrared or classic Bluetooth remote, or no permission). */
        volatile int rssi;

        @SuppressLint("MissingPermission")
        void start(Context c, String name) {
            stop();
            if (name == null) return;
            try {
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                if (a == null) return;
                for (BluetoothDevice d : a.getBondedDevices())
                    if (name.equals(d.getName()) && d.getType() != BluetoothDevice.DEVICE_TYPE_CLASSIC) {
                        gatt = d.connectGatt(c.getApplicationContext(), false, this, BluetoothDevice.TRANSPORT_LE); // joins the link the TV already has
                        return;
                    }
            } catch (RuntimeException ignored) { } // no BLUETOOTH_CONNECT, or the radio is off
        }

        @SuppressLint("MissingPermission")
        void read() { try { if (gatt != null) gatt.readRemoteRssi(); } catch (RuntimeException ignored) { } }

        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) read(); else rssi = 0;
        }

        @Override public void onReadRemoteRssi(BluetoothGatt g, int v, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS && v < 0) rssi = rssi == 0 ? v : (rssi * 2 + v) / 3;
        }

        @SuppressLint("MissingPermission")
        void stop() {
            BluetoothGatt g = gatt; gatt = null; rssi = 0;
            try { if (g != null) g.close(); } catch (RuntimeException ignored) { }
        }

        /** "near", "mid", "far" or "": a rough guess, walls and hands weaken the signal too. */
        String place() { int r = rssi; return r == 0 ? "" : r > -62 ? "near" : r > -78 ? "mid" : "far"; }
    }

    static JSONObject json(Context c, Signal s, boolean found) {
        load(c);
        String n = FindRemote.connectedName();
        try {
            return new JSONObject().put("t", "remote_info").put("name", n == null ? lastFrom : n).put("connected", n != null)
                    .put("battery", FindRemote.battery(c, n)).put("ago", lastAt == 0 ? -1 : (System.currentTimeMillis() - lastAt) / 1000)
                    .put("near", s.place()).put("found", found);
        } catch (org.json.JSONException e) { return new JSONObject(); }
    }
}
