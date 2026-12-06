package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Live numbers for the side boxes on Home: the EUR to INR rate and the weather in four cities.
 * Every value is downloaded on its own thread and reported as soon as it arrives, so one slow
 * source never holds the others back. Sources: Frankfurter (European Central Bank rates) and
 * Open-Meteo (weather). Neither needs a key.
 */
final class Feeds {
    interface Listener {
        /** text: e.g. "1 EUR = 90.12 INR". ok is false when the download failed. */
        void onRate(String text, boolean ok);

        /** city: index into CITY_NAMES. */
        void onWeather(int city, String text, boolean ok);
    }

    /** Names and coordinates of the cities shown on Home. */
    static final String[] CITY_NAMES = {"Amstelveen", "Utrecht", "Balangir, Odisha", "Chandigarh"};
    private static final double[] LAT = {52.3081, 52.0907, 20.7144, 30.7333};
    private static final double[] LON = {4.8610, 5.1214, 83.4897, 76.7794};

    private static final String RATE_URL = "https://api.frankfurter.app/latest?from=EUR&to=INR";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Feeds() {}

    static void fetch(final Listener l) {
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                final String rate = fetchRate();
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onRate(rate == null ? "rate unavailable" : rate, rate != null);
                    }
                });
            }
        });
        for (int i = 0; i < CITY_NAMES.length; i++) {
            final int city = i;
            Net.POOL.execute(new Runnable() {
                @Override
                public void run() {
                    final String w = fetchWeather(LAT[city], LON[city]);
                    UI.post(new Runnable() {
                        @Override
                        public void run() {
                            l.onWeather(city, w == null ? "weather unavailable" : w, w != null);
                        }
                    });
                }
            });
        }
    }

    /** Null when the download failed. */
    private static String fetchRate() {
        try {
            JSONObject o = new JSONObject(Net.readText(RATE_URL));
            double inr = o.getJSONObject("rates").getDouble("INR");
            return String.format(Locale.US, "1 EUR = %.2f INR", inr);
        } catch (Exception e) {
            Log.w(Vpn.TAG, "rate failed: " + e);
            return null;
        }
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
