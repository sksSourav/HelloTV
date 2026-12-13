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

    /**
     * Clock beside the calendar: slot 0 is left, 1 is right. Either a preset (Places.CLOCK_LABEL index),
     * or a place the user typed, which is kept as a name and a time zone.
     */
    int clockPlace(int slot) { return sp.getInt("clock" + slot, Places.CLOCK_DEFAULT[slot]); }
    void setClockPlace(int slot, int place) {
        sp.edit().putInt("clock" + slot, place).remove("clockName" + slot).remove("clockZone" + slot).apply();
    }
    void setClockTyped(int slot, String name, String zone) {
        sp.edit().putString("clockName" + slot, name).putString("clockZone" + slot, zone).apply();
    }
    String clockLabel(int slot) {
        String typed = sp.getString("clockName" + slot, "");
        return typed.length() > 0 ? typed : Places.CLOCK_LABEL[clockPlace(slot)];
    }
    String clockZone(int slot) {
        String typed = sp.getString("clockName" + slot, "");
        return typed.length() > 0 ? sp.getString("clockZone" + slot, "") : Places.CLOCK_ZONE[clockPlace(slot)];
    }

    /** Weather tile 0-3 (left top, left bottom, right top, right bottom). A preset or a typed place. */
    int weatherPlace(int slot) { return sp.getInt("weather" + slot, Places.WEATHER_DEFAULT[slot]); }
    void setWeatherPlace(int slot, int place) {
        sp.edit().putInt("weather" + slot, place).remove("weatherName" + slot).apply();
    }
    void setWeatherTyped(int slot, String name, double lat, double lon) {
        sp.edit().putString("weatherName" + slot, name)
                .putString("weatherLat" + slot, Double.toString(lat))
                .putString("weatherLon" + slot, Double.toString(lon)).apply();
    }
    String weatherLabel(int slot) {
        String typed = sp.getString("weatherName" + slot, "");
        return typed.length() > 0 ? typed : Places.WEATHER_LABEL[weatherPlace(slot)];
    }
    double weatherLat(int slot) {
        if (sp.getString("weatherName" + slot, "").length() > 0) return Double.parseDouble(sp.getString("weatherLat" + slot, "0"));
        return Places.WEATHER_LAT[weatherPlace(slot)];
    }
    double weatherLon(int slot) {
        if (sp.getString("weatherName" + slot, "").length() > 0) return Double.parseDouble(sp.getString("weatherLon" + slot, "0"));
        return Places.WEATHER_LON[weatherPlace(slot)];
    }

    /** Whether a news source (index into News.NAMES) is shown in the news bar. */
    boolean newsOn(int source) { return sp.getBoolean("news" + source, News.DEFAULT_ON[source]); }
    void setNewsOn(int source, boolean on) { sp.edit().putBoolean("news" + source, on).apply(); }

    /** Whether an item (index into Markets.LABEL) is shown on the markets bar under the news. */
    boolean marketOn(int item) { return sp.getBoolean("mkt" + item, Markets.DEFAULT_ON[item]); }
    void setMarketOn(int item, boolean on) { sp.edit().putBoolean("mkt" + item, on).apply(); }

    /** Faint photo behind the Home screen. */
    boolean wallpaperOn() { return sp.getBoolean("wallpaper", true); }
    void setWallpaperOn(boolean on) { sp.edit().putBoolean("wallpaper", on).apply(); }

    /** Network speed in bits (b/s) instead of bytes (B/s). */
    boolean speedBits() { return sp.getBoolean("bits", false); }
    void setSpeedBits(boolean on) { sp.edit().putBoolean("bits", on).apply(); }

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
