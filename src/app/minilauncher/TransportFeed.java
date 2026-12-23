package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Live departures for the travel boxes. Buses come from OVapi (no key; it only answers over plain HTTP, see
 * network_security.xml). Trains come from the NS travel information service, with the user's own key.
 */
final class TransportFeed {
    interface Listener {
        /** Null when the download failed. */
        void onBuses(List<Transport.Ride> buses);

        /** Null when the download failed; badKey says that NS did not accept the key. */
        void onTrains(List<Transport.Ride> trains, boolean badKey);
    }

    /** Amstelveen Busstation, buses towards Bijlmer; and where they arrive, Station Bijlmer ArenA. */
    static final String FROM_STOP = "57240018";
    static final String TO_STOP = "57250500";
    private static final String BUS_URL = "http://v0.ovapi.nl/tpc/" + FROM_STOP + "," + TO_STOP;
    /** Amsterdam Bijlmer ArenA to Utrecht Centraal. */
    private static final String TRAIN_URL = "https://gateway.apiportal.ns.nl/reisinformatie-api/api/v3/trips"
            + "?fromStation=ASB&toStation=UT&dateTime=";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private TransportFeed() {}

    /** Starts the downloads: always the buses, and the trains when there is a key. */
    static void fetch(final String nsKey, final Listener l) {
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                List<Transport.Ride> r = null;
                try {
                    r = parseBuses(Net.readText(BUS_URL));
                } catch (Exception e) {
                    Log.w(Vpn.TAG, "buses failed: " + e);
                }
                final List<Transport.Ride> buses = r;
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onBuses(buses);
                    }
                });
            }
        });
        if (nsKey.length() == 0) return;
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                List<Transport.Ride> r = null;
                boolean bad = false;
                try {
                    SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
                    f.setTimeZone(TimeZone.getTimeZone("Europe/Amsterdam"));
                    // trains from about when the first bus gets there
                    String when = f.format(new Date(System.currentTimeMillis() + 15 * 60 * 1000));
                    r = parseTrains(Net.readText(TRAIN_URL + when, "Ocp-Apim-Subscription-Key", nsKey));
                } catch (Net.HttpError e) {
                    bad = e.code == 401 || e.code == 403;
                    Log.w(Vpn.TAG, "trains failed: HTTP " + e.code);
                } catch (Exception e) {
                    Log.w(Vpn.TAG, "trains failed: " + e);
                }
                final List<Transport.Ride> trains = r;
                final boolean badKey = bad;
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onTrains(trains, badKey);
                    }
                });
            }
        });
    }

    /** Every bus that stops at both stops. The same journey has the same name at each of them. */
    static List<Transport.Ride> parseBuses(String text) throws JSONException {
        JSONObject all = new JSONObject(text);
        JSONObject from = passes(all, FROM_STOP);
        JSONObject to = passes(all, TO_STOP);
        List<Transport.Ride> out = new ArrayList<Transport.Ride>();
        for (Iterator<String> it = from.keys(); it.hasNext(); ) {
            String id = it.next();
            JSONObject a = from.getJSONObject(id);
            JSONObject b = to.optJSONObject(id);
            if (b == null) continue; // it ends before Bijlmer, or the arrival is too far ahead to be listed
            String status = a.optString("TripStopStatus");
            if ("PASSED".equals(status)) continue;
            Transport.Ride r = new Transport.Ride();
            r.line = a.optString("LinePublicNumber");
            r.plannedDep = Transport.parse(a.optString("TargetDepartureTime"));
            r.dep = or(Transport.parse(a.optString("ExpectedDepartureTime")), r.plannedDep);
            r.plannedArr = Transport.parse(b.optString("TargetArrivalTime"));
            r.arr = or(Transport.parse(b.optString("ExpectedArrivalTime")), r.plannedArr);
            r.live = !"PLANNED".equals(status) && !"UNKNOWN".equals(status);
            r.cancelled = "CANCEL".equals(status) || "CANCEL".equals(b.optString("TripStopStatus"));
            if (r.plannedDep != 0) out.add(r);
        }
        return out;
    }

    private static JSONObject passes(JSONObject all, String stop) throws JSONException {
        JSONObject p = all.getJSONObject(stop).optJSONObject("Passes");
        return p == null ? new JSONObject() : p; // OVapi gives an empty list when nothing runs
    }

    /** Direct trains only, so one leg each. */
    static List<Transport.Ride> parseTrains(String text) throws JSONException {
        JSONArray trips = new JSONObject(text).getJSONArray("trips");
        List<Transport.Ride> out = new ArrayList<Transport.Ride>();
        for (int i = 0; i < trips.length(); i++) {
            JSONObject trip = trips.getJSONObject(i);
            JSONArray legs = trip.getJSONArray("legs");
            if (legs.length() != 1) continue;
            JSONObject leg = legs.getJSONObject(0);
            JSONObject a = leg.getJSONObject("origin");
            JSONObject b = leg.getJSONObject("destination");
            Transport.Ride r = new Transport.Ride();
            r.plannedDep = Transport.parse(a.optString("plannedDateTime"));
            r.dep = or(Transport.parse(a.optString("actualDateTime")), r.plannedDep);
            r.plannedArr = Transport.parse(b.optString("plannedDateTime"));
            r.arr = or(Transport.parse(b.optString("actualDateTime")), r.plannedArr);
            r.live = a.optString("actualDateTime").length() > 0;
            r.cancelled = leg.optBoolean("cancelled") || "CANCELLED".equals(trip.optString("status"));
            if (r.plannedDep != 0) out.add(r);
        }
        return out;
    }

    private static long or(long value, long otherwise) {
        return value != 0 ? value : otherwise;
    }
}
