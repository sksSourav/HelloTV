package app.minilauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import java.net.NetworkInterface;
import java.util.Collections;

/** Talks to the official WireGuard app and reads the system's VPN state. */
final class Vpn {
    static final String TAG = "MiniLauncher";
    static final String PKG = "com.wireguard.android";
    static final String PERM = PKG + ".permission.CONTROL_TUNNELS";
    static final String ACTION_UP = PKG + ".action.SET_TUNNEL_UP";
    static final String ACTION_DOWN = PKG + ".action.SET_TUNNEL_DOWN";

    private Vpn() {}

    /**
     * True while a VPN is up. Limitation: Android's public APIs do not say which app owns a VPN, so this
     * cannot tell WireGuard apart from another VPN app. The tun interface and VPN transport are the best
     * signals available without root. The README documents this.
     */
    static boolean isUp(Context c) {
        if (tunnelInterfaceUp()) return true;
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "isUp failed: " + e);
        }
        return false;
    }

    private static boolean tunnelInterfaceUp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (ni.getName().startsWith("tun") && ni.isUp()) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "tunnel check failed: " + e);
        }
        return false;
    }

    /** True when a real (non-VPN) network with internet is available. */
    static boolean hasNetwork(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null
                        && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && !nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "hasNetwork failed: " + e);
        }
        return false;
    }

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Sends the up/down request. Returns null on success, otherwise a short reason. */
    static String send(Context c, String tunnel, boolean up) {
        if (tunnel == null || tunnel.length() == 0) return "VPN tunnel name not set";
        if (!installed(c)) return "WireGuard app is not installed";
        if (c.getPackageManager().checkPermission(PERM, c.getPackageName())
                != PackageManager.PERMISSION_GRANTED) {
            return "Remote-control permission not granted";
        }
        Intent i = new Intent(up ? ACTION_UP : ACTION_DOWN);
        i.setPackage(PKG);
        i.putExtra("tunnel", tunnel);
        i.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        c.sendBroadcast(i);
        Log.i(TAG, "sent " + (up ? "UP" : "DOWN") + " for tunnel " + tunnel);
        return null;
    }
}
