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
    /** The left clock. The calendar and the time over other apps follow it. */
    static final int MAIN_CLOCK = 0;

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

    /** What the user typed on Home for the news bar: topics with commas between them. */
    String newsTopics() {
        String typed = sp.getString("newsTopics", null);
        if (typed != null) return typed;
        // before 1.3 each source had its own switch in Settings
        List<String> on = new ArrayList<String>();
        for (int i = 0; i < News.NAMES.length; i++) {
            if (sp.getBoolean("news" + i, News.DEFAULT_ON[i])) on.add(News.NAMES[i]);
        }
        return Items.join(on);
    }
    void setNewsTopics(String t) { sp.edit().putString("newsTopics", Items.join(Items.split(t))).apply(); }

    /** What the user typed on Home for the markets bar, in the same way. */
    String marketItems() {
        String typed = sp.getString("marketItems", null);
        if (typed != null) return typed;
        List<String> on = new ArrayList<String>();
        for (int i = 0; i < Markets.LABEL.length; i++) if (sp.getBoolean("mkt" + i, true)) on.add(Markets.LABEL[i]);
        return Items.join(on);
    }
    void setMarketItems(String t) { sp.edit().putString("marketItems", Items.join(Items.split(t))).apply(); }

    /** The user's own key for train times (NS travel information). Empty until typed on Home. */
    String nsKey() { return sp.getString("nsKey", ""); }
    void setNsKey(String k) { sp.edit().putString("nsKey", k.trim()).apply(); }

    /**
     * Part of the picture, in percent on every side, that the TV may hide behind its edges. Nothing that matters is
     * drawn there.
     */
    static final int MARGIN_MAX = 8;
    int margin() { return sp.getInt("margin", 5); }
    void setMargin(int percent) { sp.edit().putInt("margin", percent).apply(); }

    /** One end of a travel box (0 left, 1 right) that the user chose, or null for the standard route. */
    Trip.Stop travelStop(int box, boolean from) { return Trip.Stop.unpack(sp.getString((from ? "from" : "to") + box, null)); }
    /** Null for both: back to the standard route. */
    void setTravel(int box, Trip.Stop from, Trip.Stop to) {
        SharedPreferences.Editor e = sp.edit();
        if (from == null || to == null) e.remove("from" + box).remove("to" + box);
        else e.putString("from" + box, from.pack()).putString("to" + box, to.pack());
        e.apply();
    }

    /** Counts a request to the trip planner. False when today's are used up; then it must not be sent. */
    boolean countTravelRequest(int max) {
        synchronized (Prefs.class) {
            long day = System.currentTimeMillis() / 86400000L;
            int used = sp.getLong("travelDay", 0) == day ? sp.getInt("travelUsed", 0) : 0;
            if (used >= max) return false;
            sp.edit().putLong("travelDay", day).putInt("travelUsed", used + 1).apply();
            return true;
        }
    }

    /** Faint photo behind the Home screen. */
    boolean wallpaperOn() { return sp.getBoolean("wallpaper", true); }
    void setWallpaperOn(boolean on) { sp.edit().putBoolean("wallpaper", on).apply(); }

    /** Network speed in bits (b/s) instead of bytes (B/s). */
    boolean speedBits() { return sp.getBoolean("bits", false); }
    void setSpeedBits(boolean on) { sp.edit().putBoolean("bits", on).apply(); }

    /** VPN, clocks, radio icons and the mute sign drawn over other apps. */
    boolean overlayOn() { return sp.getBoolean("overlay", true); }
    void setOverlayOn(boolean on) { sp.edit().putBoolean("overlay", on).apply(); }

    /** Where the VPN box starts on Home, from the left of the screen (-1 until Home has been drawn once). */
    void setVpnX(int x) { sp.edit().putInt("vpnX", x).apply(); }
    int vpnX() { return sp.getInt("vpnX", -1); }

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
