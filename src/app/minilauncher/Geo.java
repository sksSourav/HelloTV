package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;

/**
 * Finds a country or city the user typed in Settings, with Open-Meteo's place search (no key).
 * The result gives the coordinates for the weather and the time zone for the clock.
 */
final class Geo {
    interface Callback {
        /** zone is empty when the place has no time zone in the search data. */
        void onFound(String name, double lat, double lon, String zone);

        void onNotFound();
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Geo() {}

    static void find(final String query, final Callback cb) {
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                String name = null, zone = "";
                double lat = 0, lon = 0;
                boolean found = false;
                try {
                    String url = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name="
                            + URLEncoder.encode(query, "UTF-8");
                    JSONArray results = new JSONObject(Net.readText(url)).optJSONArray("results");
                    if (results != null && results.length() > 0) {
                        JSONObject r = results.getJSONObject(0);
                        name = r.getString("name");
                        lat = r.getDouble("latitude");
                        lon = r.getDouble("longitude");
                        zone = r.optString("timezone", "");
                        found = true;
                    }
                } catch (Exception e) {
                    Log.w(Vpn.TAG, "place search failed: " + e);
                }
                final boolean ok = found;
                final String n = name;
                final double la = lat, lo = lon;
                final String z = zone;
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        if (ok) cb.onFound(n, la, lo, z);
                        else cb.onNotFound();
                    }
                });
            }
        });
    }
}
