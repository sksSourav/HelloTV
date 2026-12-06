package app.minilauncher;

import android.net.TrafficStats;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;

/** Download / upload speed, sampled once per call to sample(). */
final class SpeedMeter {
    /** Bytes per second, valid after the second sample. */
    double rx, tx;

    private long lastRx, lastTx, lastAt;
    private boolean have, lastVpn;

    void reset() {
        have = false;
        rx = 0;
        tx = 0;
    }

    void sample(boolean vpnUp) {
        long[] t = readProc();
        if (t == null) {
            // Fallback: TrafficStats counts both the tunnel and the wire while a VPN is up.
            long r = TrafficStats.getTotalRxBytes();
            long x = TrafficStats.getTotalTxBytes();
            if (r == TrafficStats.UNSUPPORTED || x == TrafficStats.UNSUPPORTED) return;
            if (vpnUp) {
                r /= 2;
                x /= 2;
            }
            t = new long[] {r, x};
            if (vpnUp != lastVpn) have = false; // counters jump when the VPN flips
        }
        lastVpn = vpnUp;

        long now = SystemClock.elapsedRealtime();
        if (have && now > lastAt) {
            double s = (now - lastAt) / 1000.0;
            rx = Math.max(0, (t[0] - lastRx) / s);
            tx = Math.max(0, (t[1] - lastTx) / s);
        }
        lastRx = t[0];
        lastTx = t[1];
        lastAt = now;
        have = true;
    }

    /** Sums the physical interfaces in /proc/net/dev (wlan0, eth0, ...). Null if unreadable. */
    private static long[] readProc() {
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader("/proc/net/dev"));
            br.readLine();
            br.readLine();
            long rx = 0, tx = 0;
            boolean any = false;
            String line;
            while ((line = br.readLine()) != null) {
                int c = line.indexOf(':');
                if (c < 0) continue;
                if (skip(line.substring(0, c).trim())) continue;
                String[] f = line.substring(c + 1).trim().split("\\s+");
                if (f.length < 9) continue;
                rx += Long.parseLong(f[0]);
                tx += Long.parseLong(f[8]);
                any = true;
            }
            return any ? new long[] {rx, tx} : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (br != null) {
                try {
                    br.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static boolean skip(String n) {
        return n.equals("lo") || n.startsWith("tun") || n.startsWith("wg")
                || n.startsWith("dummy") || n.startsWith("ifb") || n.startsWith("sit")
                || n.startsWith("ip6tnl") || n.startsWith("ip_vti") || n.startsWith("p2p");
    }

    /**
     * Always 9 characters: a number of at most 2 digits, then a unit (B/s, kB/s, MB/s, GB/s,
     * or b/s, kb/s, Mb/s, Gb/s when bits are wanted). Padded so the text never shifts.
     */
    static String fixed(double bytesPerSec, boolean bits) {
        double v = bits ? bytesPerSec * 8 : bytesPerSec;
        String[] units = bits ? new String[] {"b", "kb", "Mb", "Gb"} : new String[] {"B", "kB", "MB", "GB"};
        int i = 0;
        while (v >= 1000 && i < units.length - 1) {
            v /= 1000;
            i++;
        }
        if (Math.round(v) >= 100 && i < units.length - 1) {
            v /= 1000;
            i++;
        }
        String num = v < 10 ? String.format(Locale.US, "%.1f", v) : String.format(Locale.US, "%.0f", v);
        return String.format(Locale.US, "%4s %-4s", num, units[i] + "/s");
    }
}
