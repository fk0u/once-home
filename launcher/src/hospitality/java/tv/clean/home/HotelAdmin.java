package tv.clean.home;

import android.app.admin.DeviceAdminReceiver;

/** Device-admin receiver so a hotel can provision ONCE+ as device owner (silent installs, locked default launcher). */
public class HotelAdmin extends DeviceAdminReceiver {}
