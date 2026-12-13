package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Live weather for the four tiles on Home. (Currency and index prices are in Markets.)
 * Every value is downloaded on its own thread and reported as soon as it arrives, so one slow
 * source never holds the others back. Source: Open-Meteo (weather). It needs no key.
 */
final class Feeds {
    interface Listener {
        /** slot: index of the weather tile, 0 to Places.WEATHER_SLOTS - 1. */
        void onWeather(int slot, String text, boolean ok);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Feeds() {}

    /** Returns how many downloads were started, so the caller can count them down. */
    static int fetch(final Listener l, final double[] lat, final double[] lon) {
        int started = 0;
        for (int i = 0; i < lat.length; i++) {
            started++;
            final int slot = i;
            Net.POOL.execute(new Runnable() {
                @Override
                public void run() {
                    final String w = fetchWeather(lat[slot], lon[slot]);
                    UI.post(new Runnable() {
                        @Override
                        public void run() {
                            l.onWeather(slot, w == null ? "weather unavailable" : w, w != null);
                        }
                    });
                }
            });
        }
        return started;
    }

    /** Null when the download failed. */
    private static String fetchWeather(double lat, double lon) {
        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,weather_code&timezone=auto", lat, lon);
            JSONObject cur = new JSONObject(Net.readText(url)).getJSONObject("current");
            long t = Math.round(cur.getDouble("temperature_2m"));
            return t + "°C  " + Weather.describe(cur.getInt("weather_code"));
        } catch (Exception e) {
            Log.w(Vpn.TAG, "weather failed: " + e);
            return null;
        }
    }
}
