package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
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
        new Thread(new Runnable() {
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
        }).start();
        for (int i = 0; i < CITY_NAMES.length; i++) {
            final int city = i;
            new Thread(new Runnable() {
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
            }).start();
        }
    }

    /** Null when the download failed. */
    private static String fetchRate() {
        try {
            JSONObject o = new JSONObject(get(RATE_URL));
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
            JSONObject cur = new JSONObject(get(url)).getJSONObject("current");
            long t = Math.round(cur.getDouble("temperature_2m"));
            return t + "°C  " + describe(cur.getInt("weather_code"));
        } catch (Exception e) {
            Log.w(Vpn.TAG, "weather failed: " + e);
            return null;
        }
    }

    /** WMO weather codes, as Open-Meteo reports them. */
    static String describe(int code) {
        if (code == 0) return "Clear";
        if (code <= 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 95) return "Thunderstorm";
        return "Mixed";
    }

    private static String get(String address) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(15000);
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) sb.append(line);
            in.close();
            return sb.toString();
        } finally {
            con.disconnect();
        }
    }
}
