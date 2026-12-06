package app.minilauncher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/**
 * Ad and tracker blocking for the whole TV. It uses Android's own Private DNS setting, pointed at
 * AdGuard DNS, which blocks ad and tracker domains. Nothing runs in the background and no VPN is
 * used, so it does not take the VPN slot that WireGuard needs.
 *
 * Changing Private DNS needs WRITE_SECURE_SETTINGS, which apps cannot get on their own. It is granted
 * once from a computer with adb (see README). Without it the row in Settings says SETUP.
 */
final class AdBlock {
    static final String HOST = "dns.adguard-dns.com";
    static final String GRANT_COMMAND =
            "adb shell pm grant app.minilauncher android.permission.WRITE_SECURE_SETTINGS";

    private AdBlock() {}

    static boolean granted(Context c) {
        return c.checkCallingOrSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean on(Context c) {
        return "hostname".equals(Settings.Global.getString(c.getContentResolver(), "private_dns_mode"))
                && HOST.equals(Settings.Global.getString(c.getContentResolver(), "private_dns_specifier"));
    }

    /** Turns blocking on or off. Off returns Private DNS to Android's default (opportunistic). */
    static boolean set(Context c, boolean on) {
        try {
            Settings.Global.putString(c.getContentResolver(), "private_dns_specifier", on ? HOST : "");
            Settings.Global.putString(c.getContentResolver(), "private_dns_mode", on ? "hostname" : "opportunistic");
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }
}
