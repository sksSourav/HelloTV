package app.minilauncher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads the answers of a MOTIS trip planner, such as Transitous. Plain Java, so it can be tested on a computer. */
final class Motis {
    private Motis() {}

    /** Stops from /api/v1/geocode. The same stop from several timetables is given once. */
    static List<Trip.Stop> stops(String text) {
        List<Trip.Stop> out = new ArrayList<Trip.Stop>();
        for (Object o : list(Json.read(text))) {
            Map<?, ?> m = map(o);
            String name = str(m, "name");
            if (name.length() == 0 || !(m.get("lat") instanceof Number) || !(m.get("lon") instanceof Number)) continue;
            String town = "";
            for (Object a : list(m.get("areas"))) {
                if (Boolean.TRUE.equals(map(a).get("default"))) town = str(map(a), "name");
            }
            String country = str(m, "country").toUpperCase(Locale.ROOT);
            if (country.length() > 0) town = town.length() == 0 ? country : town + ", " + country;
            Trip.Stop s = new Trip.Stop(name, town, str(m, "id"),
                    ((Number) m.get("lat")).doubleValue(), ((Number) m.get("lon")).doubleValue());
            boolean known = false;
            for (Trip.Stop k : out) known |= k.name.equals(s.name) && k.town.equals(s.town);
            if (!known) out.add(s);
        }
        return out;
    }

    /** Trips from /api/v6/plan. When nothing runs, the way on foot, if there is one. */
    static List<Trip> trips(String text) {
        Map<?, ?> all = map(Json.read(text));
        if (!(all.get("itineraries") instanceof List)) throw new IllegalArgumentException("no trips in the answer");
        List<Trip> out = trips(list(all.get("itineraries")));
        return out.isEmpty() ? trips(list(all.get("direct"))) : out;
    }

    private static List<Trip> trips(List<?> itineraries) {
        List<Trip> out = new ArrayList<Trip>();
        for (Object o : itineraries) {
            Trip t = new Trip();
            List<?> legs = list(map(o).get("legs"));
            for (Object x : legs) {
                Map<?, ?> m = map(x), from = map(m.get("from")), to = map(m.get("to"));
                Trip.Leg l = new Trip.Leg();
                l.mode = mode(str(m, "mode"));
                if (!l.walk()) {
                    l.line = first(str(m, "displayName"), str(m, "routeShortName"));
                    l.towards = str(m, "headsign");
                    l.platform = first(str(from, "track"), str(from, "scheduledTrack"));
                    l.arrivalPlatform = first(str(to, "track"), str(to, "scheduledTrack"));
                    l.cancelled = yes(m, "cancelled") || yes(from, "cancelled") || yes(to, "cancelled");
                }
                l.from = place(from);
                l.to = place(to);
                l.live = yes(m, "realTime");
                l.dep = time(str(m, "startTime"));
                l.arr = time(str(m, "endTime"));
                l.plannedDep = or(time(str(m, "scheduledStartTime")), l.dep);
                l.plannedArr = or(time(str(m, "scheduledEndTime")), l.arr);
                if (l.dep == 0 || l.arr == 0) break; // a trip with a hole in it is of no use
                t.legs.add(l);
            }
            if (!legs.isEmpty() && t.legs.size() == legs.size()) out.add(t);
        }
        return out;
    }

    /** The planner calls the ends of a trip START and END when they were given as coordinates. */
    private static String place(Map<?, ?> m) {
        String n = str(m, "name");
        return "START".equals(n) ? "the start" : "END".equals(n) ? "the destination" : n;
    }

    static String mode(String m) {
        if ("WALK".equals(m)) return "walk";
        if ("BUS".equals(m) || "COACH".equals(m)) return "bus";
        if ("SUBWAY".equals(m) || "METRO".equals(m)) return "metro";
        if (m.endsWith("RAIL") || "LONG_DISTANCE".equals(m) || "SUBURBAN".equals(m)) return "train";
        if ("AIRPLANE".equals(m)) return "flight";
        if ("ODM".equals(m) || "FLEX".equals(m)) return "taxi bus";
        return m.length() == 0 ? "ride" : m.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** "2026-12-23T12:05:00Z" or with "+01:00" at the end. */
    static long time(String s) {
        return Transport.parse(s.endsWith("Z") ? s.substring(0, s.length() - 1) + "+0000"
                : s.replaceAll("([+-]\\d\\d):(\\d\\d)$", "$1$2"));
    }

    private static long or(long value, long otherwise) {
        return value != 0 ? value : otherwise;
    }

    private static String first(String a, String b) {
        return a.length() > 0 ? a : b;
    }

    private static boolean yes(Map<?, ?> m, String key) {
        return Boolean.TRUE.equals(m.get(key));
    }

    private static String str(Map<?, ?> m, String key) {
        Object o = m.get(key);
        return o instanceof String ? ((String) o).trim() : "";
    }

    private static List<?> list(Object o) {
        return o instanceof List ? (List<?>) o : Collections.emptyList();
    }

    private static Map<?, ?> map(Object o) {
        return o instanceof Map ? (Map<?, ?>) o : Collections.emptyMap();
    }
}
