package app.minilauncher;

import android.app.ActivityManager;
import android.content.Context;
import android.util.Log;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Locale;

/** Network address and RAM for the top-right stats. RAM comes from ActivityManager, which apps may read. */
final class Stats {

    /** Wi-Fi or Ethernet IPv4 address, skipping VPN tunnels, so it shows the real LAN address. */
    static String ip() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String n = ni.getName();
                if (!ni.isUp() || ni.isLoopback() || n.startsWith("tun") || n.startsWith("wg")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception e) {
            Log.w(Vpn.TAG, "ip lookup failed: " + e);
        }
        return "no network";
    }

    /** "1.2/2.0 GB" (used / total). */
    static String ram(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        double gb = 1024.0 * 1024 * 1024;
        return String.format(Locale.US, "%.1f/%.1f GB", (mi.totalMem - mi.availMem) / gb, mi.totalMem / gb);
    }
}
