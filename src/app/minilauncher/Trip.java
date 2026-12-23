package app.minilauncher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * One way to travel from a stop to another, and the texts that the travel boxes show for it.
 * Plain Java, so it can be tested on a computer. Times are milliseconds since 1970; 0 means unknown.
 */
final class Trip {
    /** A stop or station that the user can choose. */
    static final class Stop {
        final String name;
        /** The town, and the country when it is known; can be empty. */
        final String town;
        /** The name of the stop in the timetable; can be empty. */
        final String id;
        final double lat, lon;

        Stop(String name, String town, String id, double lat, double lon) {
            this.name = name;
            this.town = town;
            this.id = id;
            this.lat = lat;
            this.lon = lon;
        }

        /** Several stops can have one name, so the town goes with it, unless the name has it already. */
        String full() {
            String t = town.split(",")[0].trim();
            return town.length() == 0 || name.contains(t) ? name : name + ", " + town;
        }

        boolean same(Stop o) {
            return name.equals(o.name) && id.equals(o.id) && lat == o.lat && lon == o.lon;
        }

        /** For Prefs. */
        String pack() {
            return clean(name) + '\n' + clean(town) + '\n' + clean(id) + '\n' + lat + '\n' + lon;
        }

        /** Null when it is not something that pack() made. */
        static Stop unpack(String s) {
            String[] p = s == null ? new String[0] : s.split("\n", -1);
            if (p.length != 5 || p[0].length() == 0) return null;
            try {
                return new Stop(p[0], p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private static String clean(String s) {
            return s.replace('\n', ' ');
        }
    }

    /** A part of the trip in one vehicle, or on foot. */
    static final class Leg {
        /** "bus", "train", "walk"... */
        String mode = "";
        /** "300", "Intercity"; can be empty. */
        String line = "";
        String towards = "", from = "", to = "", platform = "", arrivalPlatform = "";
        long plannedDep, dep, plannedArr, arr;
        boolean cancelled;
        /** False when only the timetable is known. */
        boolean live;

        boolean walk() {
            return "walk".equals(mode);
        }
    }

    final List<Leg> legs = new ArrayList<Leg>();

    /** The legs in a vehicle. */
    List<Leg> rides() {
        List<Leg> out = new ArrayList<Leg>();
        for (Leg l : legs) if (!l.walk()) out.add(l);
        return out;
    }

    boolean walkOnly() {
        return rides().isEmpty();
    }

    /** When the first vehicle leaves. */
    long leaves() {
        Leg l = walkOnly() ? legs.get(0) : rides().get(0);
        return cancelled() ? l.plannedDep : l.dep;
    }

    long arrives() {
        Leg l = legs.get(legs.size() - 1);
        return cancelled() ? l.plannedArr : l.arr;
    }

    boolean cancelled() {
        for (Leg l : legs) if (l.cancelled) return true;
        return false;
    }

    int state() {
        if (cancelled()) return Transport.CANCELLED;
        for (Leg l : rides()) if (late(l.plannedDep, l.dep) >= 1 || late(l.plannedArr, l.arr) >= 1) return Transport.LATE;
        for (Leg l : legs) if (!l.walk() && !l.live) return Transport.PLANNED;
        return walkOnly() ? Transport.PLANNED : Transport.ON_TIME;
    }

    static int late(long planned, long now) {
        return planned == 0 || now == 0 ? 0 : (int) Math.floor((now - planned) / 60000.0);
    }

    /** "13:10", or "13:10 +3" when it runs late. */
    static String time(long planned, long now) {
        if (planned == 0 && now == 0) return "time not known";
        int late = late(planned, now);
        return Transport.clock(planned != 0 ? planned : now) + (late >= 1 ? " +" + late : "");
    }

    /** "bus 300", "train". */
    private static String vehicle(Leg l, boolean withTrainName) {
        return l.line.length() == 0 || "train".equals(l.mode) && !withTrainName ? l.mode : l.mode + " " + l.line;
    }

    private static String minutes(long ms) {
        long m = Math.max(1, Math.round(ms / 60000.0));
        return m < 60 ? m + " min" : m / 60 + " h" + (m % 60 == 0 ? "" : " " + m % 60 + " min");
    }

    String changes() {
        int n = rides().size() - 1;
        return n <= 0 ? "direct" : n == 1 ? "1 change" : n + " changes";
    }

    /** Trips that can still be taken, soonest first. One on foot has no time to miss. */
    static List<Trip> upcoming(List<Trip> all, long now) {
        List<Trip> out = new ArrayList<Trip>();
        for (Trip t : all) if (!t.legs.isEmpty() && (t.walkOnly() || t.leaves() >= now)) out.add(t);
        Collections.sort(out, new Comparator<Trip>() {
            @Override
            public int compare(Trip a, Trip b) {
                long x = a.leaves(), y = b.leaves();
                return x < y ? -1 : x > y ? 1 : 0;
            }
        });
        return out;
    }

    /** What a box shows: at most Transport.ROWS trips, and always one that runs when there is one. */
    static List<Transport.Row> rows(List<Trip> all, long now) {
        List<Trip> up = upcoming(all, now);
        List<Trip> some = new ArrayList<Trip>(up.subList(0, Math.min(Transport.ROWS, up.size())));
        boolean runs = false;
        for (Trip t : some) runs |= !t.cancelled();
        for (Trip t : up) {
            if (runs) break;
            if (!t.cancelled()) {
                some.set(some.size() - 1, t);
                runs = true;
            }
        }
        List<Transport.Row> rows = new ArrayList<Transport.Row>();
        for (Trip t : some) rows.add(t.row());
        return rows;
    }

    private Transport.Row row() {
        Transport.Row r = new Transport.Row();
        r.state = state();
        if (walkOnly()) {
            r.time = "walk";
            r.line = minutes(arrives() - leaves());
            r.detail = "nothing to wait for";
            return r;
        }
        Leg first = rides().get(0);
        r.time = r.state == Transport.CANCELLED ? Transport.clock(first.plannedDep) : time(first.plannedDep, first.dep);
        StringBuilder sb = new StringBuilder();
        for (Leg l : rides()) sb.append(sb.length() > 0 ? ", " : "").append(vehicle(l, false));
        r.line = sb.toString();
        if (r.state == Transport.CANCELLED) {
            StringBuilder c = new StringBuilder();
            for (Leg l : rides()) if (l.cancelled) c.append(c.length() > 0 ? ", " : "").append(vehicle(l, false));
            r.detail = rides().size() == 1 ? "cancelled" : c + " cancelled";
        } else {
            r.detail = "arrives " + Transport.clock(arrives()) + ", " + changes()
                    + (r.state == Transport.PLANNED ? ", no live time" : "");
        }
        return r;
    }

    /** The first line of a trip in the details: "13:10 - 13:26, 16 min, direct". */
    String heading() {
        if (walkOnly()) return "Walk, " + minutes(arrives() - leaves());
        String s = Transport.clock(leaves());
        if (arrives() != 0) s += " \u2192 " + Transport.clock(arrives()) + ", " + minutes(arrives() - leaves());
        return s + ", " + changes() + (cancelled() ? ", cancelled" : "");
    }

    /** Every leg in full, one text each. */
    List<String> details() {
        List<String> out = new ArrayList<String>();
        for (Leg l : legs) {
            if (l.walk()) {
                out.add("Walk " + minutes(l.arr - l.dep) + (l.to.length() > 0 ? " to " + l.to : ""));
                continue;
            }
            out.add(vehicle(l, true) + (l.towards.length() > 0 ? " towards " + l.towards : "")
                    + (l.cancelled ? " \u2013 CANCELLED" : l.live ? "" : " (no live time)")
                    + "\n" + time(l.plannedDep, l.cancelled ? l.plannedDep : l.dep) + "  " + at(l.from, l.platform)
                    + "\n" + time(l.plannedArr, l.cancelled ? l.plannedArr : l.arr) + "  " + at(l.to, l.arrivalPlatform));
        }
        return out;
    }

    private static String at(String stop, String platform) {
        return platform.length() == 0 ? stop : stop + ", platform " + platform;
    }
}
