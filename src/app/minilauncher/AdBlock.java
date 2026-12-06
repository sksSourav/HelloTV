package app.minilauncher;

import android.content.ContentResolver;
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

    /**
     * Turns blocking on or off. The order matters: when turning on, the server name is set before the
     * mode, and when turning off the mode goes back to default before the name is cleared, so the
     * resolver never sees "hostname" mode with no server name. If a write fails, the old values are
     * put back. Returns true only when the read-back matches what was asked for.
     */
    static boolean set(Context c, boolean on) {
        ContentResolver cr = c.getContentResolver();
        String oldMode = Settings.Global.getString(cr, "private_dns_mode");
        String oldSpec = Settings.Global.getString(cr, "private_dns_specifier");
        try {
            if (on) {
                Settings.Global.putString(cr, "private_dns_specifier", HOST);
                Settings.Global.putString(cr, "private_dns_mode", "hostname");
            } else {
                Settings.Global.putString(cr, "private_dns_mode", "opportunistic");
                Settings.Global.putString(cr, "private_dns_specifier", "");
            }
        } catch (SecurityException e) {
            return false; // permission missing: nothing was written
        } catch (RuntimeException e) {
            restore(cr, oldMode, oldSpec);
            return false;
        }
        if (on == on(c)) return true;
        // The writes went through but the read-back does not match (the setting was overridden or
        // the write was ignored). Put the old values back so the TV is not left half-changed.
        restore(cr, oldMode, oldSpec);
        return false;
    }

    private static void restore(ContentResolver cr, String mode, String spec) {
        try {
            Settings.Global.putString(cr, "private_dns_mode", mode == null ? "opportunistic" : mode);
            Settings.Global.putString(cr, "private_dns_specifier", spec == null ? "" : spec);
        } catch (RuntimeException ignored) {
            // nothing more can be done from here
        }
    }
}
