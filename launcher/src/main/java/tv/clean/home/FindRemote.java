package tv.clean.home;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.view.Gravity;
import android.view.InputDevice;

import tech.kousozo.tahoetv.core.I18n;

/** Find the remote: is it connected, how far from the TV, its battery, and the last key it sent. Everything is read while the
 *  sheet is open (every 2 s) and also sent to the phones. Opened from the phone it listens for the remote: the first key
 *  pressed, under a cushion for instance, makes the phone ring. From here the TV can make a lost phone ring too. */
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

    private final Runnable tick = this::beat;
    private final RemoteWatch.Signal signal = new RemoteWatch.Signal();
    private String watched;
    /** Started from the phone and still looking. */
    private boolean hunting;
    private boolean found;

    FindRemote(Home h, boolean hunt) { super(h, 560, Gravity.CENTER); hunting = hunt; RemoteWatch.load(h); rebuild(); }

    /** A key of the real remote while the phone is looking for it: that is the moment to ring. */
    boolean found() {
        if (!hunting) return false;
        hunting = false; found = true;
        tell(true); rebuild();
        postDelayed(() -> { if (isAttachedToWindow() && home.sheetView == this) home.backSheet(); }, 8000); // back to what was on
        return true;
    }

    private void tell(boolean f) { if (home.companion != null) home.companion.broadcast(RemoteWatch.json(home, signal, f)); }

    @Override void fill() {
        Home h = home;
        String lang = TvViewer.get(h).getLanguage();
        header(I18n.get(lang, found ? "findremote.found_sub" : hunting ? "findremote.tv_hint" : "findremote.sub"),
                I18n.get(lang, found ? "findremote.found" : hunting ? "findremote.hunt_title" : "findremote.title"));
        String n = connectedName();
        String was = RemoteWatch.lastFrom;
        add(new Sheets.Item(R.drawable.ic_bluetooth, I18n.get(lang, "findremote.status"),
                n != null ? I18n.get(lang, "findremote.connected", n) : was.isEmpty() ? I18n.get(lang, "findremote.none") : I18n.get(lang, "findremote.last_known", was), null).wide().on(n != null));
        String place = signal.place();
        if (!place.isEmpty()) add(new Sheets.Item(R.drawable.ic_wifi, I18n.get(lang, "findremote.signal"), I18n.get(lang, "findremote." + place), null).wide());
        int b = battery(h, n);
        add(new Sheets.Item(R.drawable.ic_gamepad_2, I18n.get(lang, "findremote.battery"),
                b < 0 ? I18n.get(lang, "findremote.unknown") : b <= LOW ? I18n.get(lang, "findremote.battery_low", b) : b + "%", null).wide());
        add(new Sheets.Item(R.drawable.ic_clock, I18n.get(lang, "findremote.last"), last(home, lang), null).wide());
        if (!hunting) add(new Sheets.Item(R.drawable.ic_gamepad_2, I18n.get(lang, "rk.title"), I18n.get(lang, "rk.open_sub"), () -> h.openSheet(new RemoteSheet(h))).wide());
        if (h.companion != null && h.companion.pairedCount() > 0) // the other way round: the phone is what is missing
            add(new Sheets.Item(R.drawable.ic_bell, I18n.get(lang, "findremote.ring_phone"), I18n.get(lang, "findremote.ring_sub"), () -> {
                try { h.companion.broadcast(new org.json.JSONObject().put("t", "ring_phone")); } catch (org.json.JSONException ignored) { }
                h.toast(I18n.get(lang, h.companion.reaches() ? "findremote.ring_sent" : "findremote.ring_sub")); // no phone is listening: say what it takes
            }).wide());
        else add(new Sheets.Item(R.drawable.ic_smartphone, I18n.get(lang, "findremote.phone"), I18n.get(lang, "findremote.phone_sub"), () -> { h.closeSheet(); h.openPair(); }).wide());
    }

    private static String last(Context c, String lang) {
        if (RemoteWatch.lastAt == 0) return I18n.get(lang, "findremote.never");
        long min = (System.currentTimeMillis() - RemoteWatch.lastAt) / 60000;
        if (min < 1) return I18n.get(lang, "findremote.just_now", RemoteWatch.lastFrom);
        if (min < 180) return I18n.get(lang, "findremote.min_ago", min, RemoteWatch.lastFrom);
        return new java.text.SimpleDateFormat("EEEE " + Acct.hm(c), java.util.Locale.forLanguageTag(lang)).format(new java.util.Date(RemoteWatch.lastAt)) + " · " + RemoteWatch.lastFrom;
    }

    private void beat() {
        if (!isAttachedToWindow()) return;
        String n = connectedName();
        if (!java.util.Objects.equals(n, watched)) { watched = n; signal.start(home, n); }
        signal.read();
        tell(false);
        refresh();
        removeCallbacks(tick); postDelayed(tick, 2000);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); signal.stop(); super.onDetachedFromWindow(); }
}
