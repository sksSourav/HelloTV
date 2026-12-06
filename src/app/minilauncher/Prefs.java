package app.minilauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Tiny settings store. Everything has a sensible default. */
final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("mini", Context.MODE_PRIVATE);
    }

    /** WireGuard tunnel name (1-15 chars). Empty until set with install.sh --tunnel NAME. */
    String tunnel() { return sp.getString("tunnel", ""); }
    void setTunnel(String t) { sp.edit().putString("tunnel", t).apply(); }

    /** Desired VPN state. Defaults to ON so the launcher auto-connects. */
    boolean wantVpn() { return sp.getBoolean("want", true); }
    void setWantVpn(boolean on) { sp.edit().putBoolean("want", on).apply(); }

    boolean clock24() { return sp.getBoolean("h24", true); }
    void setClock24(boolean on) { sp.edit().putBoolean("h24", on).apply(); }

    /** Faint photo behind the Home screen. */
    boolean wallpaperOn() { return sp.getBoolean("wallpaper", true); }
    void setWallpaperOn(boolean on) { sp.edit().putBoolean("wallpaper", on).apply(); }

    /** Network speed in bits (b/s) instead of bytes (B/s). */
    boolean speedBits() { return sp.getBoolean("bits", false); }
    void setSpeedBits(boolean on) { sp.edit().putBoolean("bits", on).apply(); }

    /** Wi-Fi name and password for the QR code on Home. Set once over adb; Android does not let apps read them. */
    String wifiSsid() { return sp.getString("wifi_ssid", ""); }
    String wifiPass() { return sp.getString("wifi_pass", ""); }
    /** Shows the Wi-Fi QR code in the top-right box. Off until turned on in Settings. */
    boolean wifiQrOn() { return sp.getBoolean("wifi_qr", false); }
    void setWifiQrOn(boolean on) { sp.edit().putBoolean("wifi_qr", on).apply(); }
    void setWifiSsid(String ssid) { sp.edit().putString("wifi_ssid", ssid).apply(); }
    void setWifiPass(String pass) { sp.edit().putString("wifi_pass", pass).apply(); }
    void setWifi(String ssid, String pass) { sp.edit().putString("wifi_ssid", ssid).putString("wifi_pass", pass).apply(); }

    /** VPN pill drawn over other apps. */
    boolean overlayOn() { return sp.getBoolean("overlay", true); }
    void setOverlayOn(boolean on) { sp.edit().putBoolean("overlay", on).apply(); }

    /** Screen position of the VPN icon on Home (-1 until Home has been drawn once). */
    void setVpnPos(int x, int y) { sp.edit().putInt("vpnX", x).putInt("vpnY", y).apply(); }
    int vpnX() { return sp.getInt("vpnX", -1); }
    int vpnY() { return sp.getInt("vpnY", -1); }

    /** Flattened ComponentNames of the apps pinned to Home, in order. */
    List<String> pinned() {
        List<String> out = new ArrayList<String>();
        for (String s : sp.getString("pinned", "").split(";")) {
            if (s.length() > 0) out.add(s);
        }
        return out;
    }

    void setPinned(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (sb.length() > 0) sb.append(';');
            sb.append(s);
        }
        sp.edit().putString("pinned", sb.toString()).apply();
    }
}
