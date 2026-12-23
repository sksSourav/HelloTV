package app.minilauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.net.URLEncoder;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Trips between any two stops, from Transitous: a free planner run by volunteers, without a key. It asks apps to say
 * who they are, to name its sources, and to keep to a small number of requests; see DAY_MAX and MainActivity.
 */
final class Transitous implements TripSource {
    /** Off until the user has chosen this source. While it is off, nothing is ever sent. */
    static final boolean ALLOWED = false;
    /** How the people of Transitous can reach the maker of this app. */
    private static final String CONTACT = "";
    private static final String BASE = "https://api.transitous.org/api/";
    /** Requests in a day. Two boxes that are looked at all day and all night need 576. */
    static final int DAY_MAX = 600;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    /** Stops that the planner no longer knows by their id; their coordinates still work. */
    private static final Set<String> GONE = Collections.synchronizedSet(new HashSet<String>());

    private final Prefs prefs;
    private final String agent;

    Transitous(Context c) {
        prefs = new Prefs(c);
        String version = "";
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            // this app is always there
        }
        agent = "HelloTV/" + version + (CONTACT.length() > 0 ? " (" + CONTACT + ")" : "");
    }

    @Override
    public String credit() {
        return "Times from Transitous. Sources: https://transitous.org/sources";
    }

    @Override
    public void search(String text, Found<Trip.Stop> found) {
        ask("v1/geocode?type=STOP&text=" + encode(text), null, null, found);
    }

    @Override
    public void trips(Trip.Stop from, Trip.Stop to, Found<Trip> found) {
        ask(null, from, to, found);
    }

    /** Either a search, or a trip between two stops. */
    private <T> void ask(final String search, final Trip.Stop from, final Trip.Stop to, final Found<T> found) {
        if (!ALLOWED) {
            answer(found, null, "not switched on yet");
            return;
        }
        Net.POOL.execute(new Runnable() {
            @SuppressWarnings("unchecked")
            @Override
            public void run() {
                List<T> r = null;
                String why = "no answer now";
                try {
                    if (search != null) {
                        r = (List<T>) Motis.stops(get(search));
                    } else {
                        String text;
                        try {
                            text = get(plan(from, to));
                        } catch (Net.HttpError e) {
                            boolean byId = place(from).equals(from.id) || place(to).equals(to.id);
                            if (!byId || e.code != 400 && e.code != 404) throw e;
                            GONE.add(from.id);
                            GONE.add(to.id);
                            text = get(plan(from, to));
                        }
                        r = (List<T>) Motis.trips(text);
                    }
                } catch (TooMany e) {
                    why = "enough requests for today";
                } catch (Exception e) {
                    Log.w(Vpn.TAG, "travel failed: " + (e instanceof Net.HttpError ? "HTTP " + ((Net.HttpError) e).code : e.getClass().getSimpleName()));
                }
                answer(found, r, why);
            }
        });
    }

    private static final class TooMany extends Exception {}

    private String get(String path) throws Exception {
        if (!prefs.countTravelRequest(DAY_MAX)) throw new TooMany();
        return Net.readText(BASE + path, "User-Agent", agent);
    }

    private static String plan(Trip.Stop from, Trip.Stop to) {
        return "v6/plan?numItineraries=5&detailedLegs=false&fromPlace=" + encode(place(from)) + "&toPlace=" + encode(place(to));
    }

    private static String place(Trip.Stop s) {
        return s.id.length() > 0 && !GONE.contains(s.id) ? s.id : String.format(Locale.US, "%.6f,%.6f", s.lat, s.lon);
    }

    private static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private static <T> void answer(final Found<T> found, final List<T> what, final String why) {
        UI.post(new Runnable() {
            @Override
            public void run() {
                found.onFound(what, why);
            }
        });
    }
}
