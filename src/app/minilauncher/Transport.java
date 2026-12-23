package app.minilauncher;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Works out what the two travel boxes on Home show: the next buses from Amstelveen to Amsterdam Bijlmer ArenA, and
 * for Utrecht the first train that each bus can catch there. Plain Java, so it can be tested on a computer.
 * All times are milliseconds since 1970; 0 means unknown.
 */
final class Transport {
    /** Walking from the bus platform to the train platform at Bijlmer ArenA. */
    static final long CHANGE_MS = 4 * 60 * 1000;
    static final int ROWS = 3;
    static final int ON_TIME = 0, LATE = 1, CANCELLED = 2;
    /** Only the timetable is known, so nobody knows whether it is on time. */
    static final int PLANNED = 3;

    /** One bus or train between two stops. */
    static final class Ride {
        String line = "";
        long plannedDep, dep, plannedArr, arr;
        boolean cancelled;
        /** False when only the timetable is known. */
        boolean live = true;

        int state() {
            return cancelled ? CANCELLED : minutesLate() >= 1 ? LATE : live ? ON_TIME : PLANNED;
        }

        int minutesLate() {
            return (int) Math.floor((dep - plannedDep) / 60000.0);
        }
    }

    /** One line in a box. */
    static final class Row {
        int state;
        /** "11:47", or "11:47 +3" when it runs late. */
        String time;
        /** "bus 300". */
        String line;
        /** "arrives 12:08", "train 12:19 (arrow) 12:37", or why that is not known. */
        String detail;
    }

    private Transport() {}

    /** Buses that have not left yet, soonest first. A cancelled bus stays until its planned time has passed. */
    static List<Ride> upcoming(List<Ride> rides, long now) {
        List<Ride> out = new ArrayList<Ride>();
        for (Ride r : rides) if ((r.cancelled ? r.plannedDep : r.dep) >= now) out.add(r);
        Collections.sort(out, new Comparator<Ride>() {
            @Override
            public int compare(Ride a, Ride b) {
                long x = a.cancelled ? a.plannedDep : a.dep, y = b.cancelled ? b.plannedDep : b.dep;
                return x < y ? -1 : x > y ? 1 : 0;
            }
        });
        return out;
    }

    /** At most ROWS rides, soonest first, and always at least one that runs when there is one. */
    static List<Ride> pick(List<Ride> rides, long now) {
        List<Ride> all = upcoming(rides, now);
        if (all.size() <= ROWS) return all;
        List<Ride> out = new ArrayList<Ride>(all.subList(0, ROWS));
        for (Ride r : out) if (!r.cancelled) return out;
        for (Ride r : all) {
            if (!r.cancelled) {
                out.set(ROWS - 1, r);
                break;
            }
        }
        return out;
    }

    /** Rows for the Bijlmer box. */
    static List<Row> bus(List<Ride> buses, long now) {
        List<Row> rows = new ArrayList<Row>();
        for (Ride b : pick(buses, now)) rows.add(busRow(b));
        return rows;
    }

    /**
     * Rows for the Utrecht box: each bus with the first train it can catch.
     * Without train information (trains is null) it shows when the bus is at Bijlmer.
     */
    static List<Row> busAndTrain(List<Ride> buses, List<Ride> trains, long now) {
        List<Row> rows = new ArrayList<Row>();
        for (Ride b : pick(buses, now)) {
            Row row = busRow(b);
            rows.add(row);
            if (b.cancelled) continue;
            if (trains == null) {
                if (b.arr != 0) row.detail = "at Bijlmer " + clock(b.arr);
                continue;
            }
            long ready = b.arr + CHANGE_MS;
            long plannedReady = b.plannedArr + CHANGE_MS;
            Ride next = null;
            Ride lost = null;
            for (Ride t : upcoming(trains, 0)) {
                if (t.cancelled) {
                    if (lost == null && t.plannedDep >= plannedReady && next == null) lost = t;
                } else if (next == null && t.dep >= ready) {
                    next = t;
                }
            }
            if (next == null) {
                row.detail = b.arr == 0 ? "no arrival time yet" : "train time not known yet";
                continue;
            }
            row.detail = (lost != null ? clock(lost.plannedDep) + " cancelled, " : "train ") + time(next)
                    + " \u2192 " + clock(next.arr);
            if ((row.state == ON_TIME || row.state == PLANNED) && (lost != null || next.state() == LATE)) row.state = LATE;
        }
        return rows;
    }

    /** The same journeys for the details screen: each bus, with the first train it can catch when trains are known. */
    static List<Trip> trips(List<Ride> buses, List<Ride> trains, long now) {
        List<Trip> out = new ArrayList<Trip>();
        for (Ride b : upcoming(buses, now)) {
            Trip t = new Trip();
            t.legs.add(leg("bus", b, "Amstelveen Busstation", "Station Bijlmer ArenA, Amsterdam"));
            if (trains != null) {
                for (Ride r : upcoming(trains, 0)) {
                    if (r.cancelled || b.arr == 0 || r.dep < b.arr + CHANGE_MS) continue;
                    t.legs.add(leg("train", r, "Amsterdam Bijlmer ArenA", "Utrecht Centraal"));
                    break;
                }
            }
            out.add(t);
        }
        return out;
    }

    private static Trip.Leg leg(String mode, Ride r, String from, String to) {
        Trip.Leg l = new Trip.Leg();
        l.mode = mode;
        l.line = r.line;
        l.from = from;
        l.to = to;
        l.plannedDep = r.plannedDep;
        l.dep = r.dep;
        l.plannedArr = r.plannedArr;
        l.arr = r.arr;
        l.cancelled = r.cancelled;
        l.live = r.live;
        return l;
    }

    private static Row busRow(Ride b) {
        Row row = new Row();
        row.state = b.state();
        row.time = b.cancelled ? clock(b.plannedDep) : time(b);
        row.line = "bus " + b.line;
        row.detail = b.cancelled ? "cancelled" : b.arr == 0 ? "no arrival time yet"
                : "arrives " + clock(b.arr) + (row.state == PLANNED ? ", no live time" : "");
        return row;
    }

    /** The planned time, with the minutes it runs late: "11:47 +3". */
    private static String time(Ride r) {
        int late = r.minutesLate();
        return clock(r.plannedDep) + (late >= 1 ? " +" + late : "");
    }

    /** Always Dutch time, whatever the TV is set to. */
    static String clock(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Amsterdam"));
        return f.format(new Date(ms));
    }

    /** "2026-12-23T11:47:26" in Dutch time, or with a zone at the end ("+0100"). 0 when it is missing or broken. */
    static long parse(String s) {
        if (s == null || s.length() < 19) return 0;
        boolean zoned = s.length() > 19;
        SimpleDateFormat f = new SimpleDateFormat(zoned ? "yyyy-MM-dd'T'HH:mm:ssZ" : "yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Amsterdam"));
        try {
            return f.parse(s).getTime();
        } catch (java.text.ParseException e) {
            return 0;
        }
    }
}
