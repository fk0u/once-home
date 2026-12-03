package tv.clean.home;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.view.Gravity;
import android.view.InputDevice;

import tech.kousozo.tahoetv.core.I18n;

/** D4 Find the Remote: is the Bluetooth remote connected, its battery, and the last key a real remote sent.
 *  No background work: everything is read while the sheet is open (refreshed every 2 s) or the Control Center is drawn.
 *  The phone's "Lost your remote?" opens this sheet; meanwhile the phone app is a full remote. */
final class FindRemote extends Sheets.Grid {
    static final int LOW = 20; // percent: the Control Center warns below this

    /** The connected external remote: an input device that isn't virtual or built in (CEC, keypad), with a D-pad or keys. */
    static String connectedName() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual() || !external(d)) continue;
            if ((d.getSources() & (InputDevice.SOURCE_DPAD | InputDevice.SOURCE_KEYBOARD)) != 0) return d.getName();
        }
        return null;
    }

    private static boolean external(InputDevice d) {
        try { return (boolean) InputDevice.class.getMethod("isExternal").invoke(d); } // public from API 29, hidden before
        catch (Exception e) { return false; }
    }

    /** Battery of the bonded Bluetooth device behind that input device, -1 if unknown. */
    static int battery(Context c, String name) {
        if (name == null) return -1;
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null) return -1;
            for (BluetoothDevice d : a.getBondedDevices()) if (name.equals(d.getName())) return DeviceSettings.battery(d);
        } catch (RuntimeException ignored) { } // incl. SecurityException without BLUETOOTH_CONNECT
        return -1;
    }

    /** One line for the Control Center's Bluetooth tile: remote name and battery, a warning when low; null without a remote. */
    static String summary(Context c, String lang) {
        String n = connectedName();
        if (n == null) return null;
        int b = battery(c, n);
        if (b >= 0 && b <= LOW) return I18n.get(lang, "findremote.battery_low", b);
        return b >= 0 ? n + " · " + b + "%" : n;
    }

    private final Runnable tick = this::refresh;

    FindRemote(Home h) { super(h, 560, Gravity.CENTER); rebuild(); }

    @Override void fill() {
        Home h = home;
        String lang = TvViewer.get(h).getLanguage();
        header(I18n.get(lang, "findremote.sub"), I18n.get(lang, "findremote.title"));
        String n = connectedName();
        add(new Sheets.Item(R.drawable.ic_bluetooth, I18n.get(lang, "findremote.status"),
                n == null ? I18n.get(lang, "findremote.none") : I18n.get(lang, "findremote.connected", n), null).wide());
        int b = battery(h, n);
        add(new Sheets.Item(R.drawable.ic_gamepad_2, I18n.get(lang, "findremote.battery"),
                b < 0 ? I18n.get(lang, "findremote.unknown") : b <= LOW ? I18n.get(lang, "findremote.battery_low", b) : b + "%", null).wide());
        String last;
        if (h.lastKeyAt == 0) last = I18n.get(lang, "findremote.never");
        else {
            long min = (System.currentTimeMillis() - h.lastKeyAt) / 60000;
            last = min < 1 ? I18n.get(lang, "findremote.just_now", h.lastKeyFrom) : I18n.get(lang, "findremote.min_ago", min, h.lastKeyFrom);
        }
        add(new Sheets.Item(R.drawable.ic_clock, I18n.get(lang, "findremote.last"), last, null).wide());
        add(new Sheets.Item(R.drawable.ic_smartphone, I18n.get(lang, "findremote.phone"), I18n.get(lang, "findremote.phone_sub"), h::closeSheet).wide());
    }

    @Override void refresh() { super.refresh(); removeCallbacks(tick); if (isAttachedToWindow()) postDelayed(tick, 2000); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); postDelayed(tick, 2000); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
}
