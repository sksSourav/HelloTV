package app.minilauncher;

/** Plain-Java checks for the launcher's pure helpers. Run with ./test.sh. No Android needed. */
public final class LauncherTest {
    private static int failures;
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) {
        // Weather codes
        check("Clear".equals(Weather.describe(0)), "code 0 is Clear");
        check("Partly cloudy".equals(Weather.describe(2)), "code 2 is Partly cloudy");
        check("Cloudy".equals(Weather.describe(3)), "code 3 is Cloudy");
        check("Fog".equals(Weather.describe(45)), "code 45 is Fog");
        check("Rain".equals(Weather.describe(63)), "code 63 is Rain");
        check("Snow".equals(Weather.describe(73)), "code 73 is Snow");
        check("Showers".equals(Weather.describe(81)), "code 81 is Showers");
        check("Thunderstorm".equals(Weather.describe(95)), "code 95 is Thunderstorm");
        check("Mixed".equals(Weather.describe(4)), "unassigned codes fall back to Mixed");

        // Places: the lists that Settings cycles through must agree with each other
        check(Places.CLOCK_LABEL.length == Places.CLOCK_ZONE.length, "clock labels and zones have the same length");
        check(Places.WEATHER_LABEL.length == Places.WEATHER_LAT.length
                && Places.WEATHER_LABEL.length == Places.WEATHER_LON.length, "weather labels and coordinates match");

        // The lists typed on Home
        check("[World, Formula 1, India]".equals(Items.split(" World,, Formula  1 , world;India,").toString()), "typed list is cleaned");
        check(Items.split("  ,, ").isEmpty(), "an empty list stays empty");
        check("A, B".equals(Items.join(Items.split("A,B"))), "a list is joined with commas");
        check("INR".equals(Items.currencies("eur = inr")[1]) && "USD".equals(Items.currencies("USD/EUR")[0]), "two currencies");
        check(Items.currencies("NIFTY 50") == null && Items.currencies("S&P 500") == null, "an index is not a currency");

        mute();
        trips();
        transitous();
        pages();
        transport();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) System.exit(1);
    }

    private static Transport.Ride ride(String line, String dep, int late, String arr, boolean cancelled) {
        Transport.Ride r = new Transport.Ride();
        r.line = line;
        r.plannedDep = at(dep);
        r.dep = r.plannedDep + late * 60000L;
        r.plannedArr = at(arr);
        r.arr = r.plannedArr + late * 60000L;
        r.cancelled = cancelled;
        return r;
    }

    private static long at(String clock) {
        return Transport.parse("2026-12-23T" + clock + ":00");
    }

    private static String show(java.util.List<Transport.Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (Transport.Row r : rows) {
            sb.append(r.state).append(' ').append(r.time).append(' ').append(r.line).append(' ').append(r.detail).append('|');
        }
        return sb.toString();
    }

    private static String leg(String mode, String line, String dep, String arr, int late, String more) {
        return "{'mode':'" + mode + "','displayName':'" + line + "','headsign':'Far Away','realTime':true,"
                + "'from':{'name':'A " + mode + "','lat':52.1,'lon':4.9,'scheduledTrack':'4','track':'5b'},"
                + "'to':{'name':'B " + mode + "','lat':52.2,'lon':5,'scheduledTrack':'7'},"
                + "'scheduledStartTime':'2026-12-23T" + dep + ":00Z','scheduledEndTime':'2026-12-23T" + arr + ":00Z',"
                + "'startTime':'" + utc(dep, late) + "','endTime':'" + utc(arr, late) + "'" + more + "}";
    }

    private static String utc(String clock, int late) {
        int m = Integer.parseInt(clock.substring(0, 2)) * 60 + Integer.parseInt(clock.substring(3)) + late;
        return String.format("2026-12-23T%02d:%02d:00Z", m / 60, m % 60);
    }

    private static String trip(String... legs) {
        return "{'duration':1,'transfers':0,'legs':[" + String.join(",", legs) + "]}";
    }

    private static java.util.List<Trip> plan(String... trips) {
        return Motis.trips(("{'itineraries':[" + String.join(",", trips) + "],'direct':["
                + trip(leg("WALK", "", "10:00", "10:12", 0, "")) + "]}").replace('\'', '"'));
    }

    private static boolean refused(String text) {
        try {
            Motis.trips(text);
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static String file(String name) {
        try {
            return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/data", name)), "UTF-8");
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Real answers, shortened. */
    private static void transitous() {
        java.util.List<Trip> t = Motis.trips(file("transitous-plan.json"));
        String rows = show(Trip.rows(t, at("13:50")));
        check(("1 13:59 +1 bus 300 arrives 14:18, direct|0 14:03 bus 356, train arrives 14:38, 1 change|"
                + "1 14:27 +2 train, train arrives 15:59, 1 change|").equals(rows), "real trips: " + rows);
        String all = String.join("/", t.get(0).details());
        check(all.contains("train IC30 towards Nijmegen") && all.contains("14:22  Amsterdam Bijlmer ArenA, platform 7")
                && all.contains("14:38  Utrecht Centraal, platform 19"), "real details: " + all);
        java.util.List<Trip.Stop> s = Motis.stops(file("transitous-stops.json"));
        check(s.size() == 6 && "nl-OpenOV_NL:S:57240010".equals(s.get(0).id)
                && "Amstelveen, Amstelveen Busstation".equals(s.get(0).full())
                && "Utrecht Centraal".equals(s.get(3).full()), "real stops");
    }

    private static void trips() {
        String walk = leg("WALK", "", "10:00", "10:04", 0, "");
        String bus = leg("BUS", "300", "10:05", "10:20", 0, "");
        String train = leg("REGIONAL_RAIL", "Sprinter", "10:30", "10:50", 0, "");
        long at = at("11:00"); // the answers are in world time, an hour behind the Netherlands
        check("0 11:05 bus 300, train arrives 11:50, 1 change|".equals(show(Trip.rows(plan(trip(walk, bus, walk, train)), at))),
                "on time: " + show(Trip.rows(plan(trip(walk, bus, walk, train)), at)));
        check("1 11:05 +3 bus 300 arrives 11:23, direct|".equals(show(Trip.rows(plan(
                trip(leg("BUS", "300", "10:05", "10:20", 3, ""))), at))), "late");
        check("2 11:05 bus 300, train train cancelled|".equals(show(Trip.rows(plan(
                trip(bus, leg("LONG_DISTANCE", "IC 1", "10:30", "10:50", 0, ",'cancelled':true"))), at))), "cancelled train");
        check("3 11:05 bus 300 arrives 11:20, direct, no live time|".equals(show(Trip.rows(plan(
                trip(bus.replace("true", "false"))), at))), "without live times it is not called on time");
        check("3 11:05 bus 300, train arrives 11:50, 1 change, no live time|".equals(show(Trip.rows(plan(
                trip(bus, train.replace("true", "false"))), at))), "live for one leg only is not on time either");
        check("3 walk 12 min nothing to wait for|".equals(show(Trip.rows(plan(), at("23:00")))), "on foot only");
        check(Trip.rows(Motis.trips("{\"itineraries\":[],\"direct\":[]}"), at).isEmpty()
                && Trip.rows(Motis.trips("{\"itineraries\":[]}"), at).isEmpty(), "no trips found");
        check(refused("{\"error\":\"x\"}") && refused("[]") && refused("<html>") && refused(""), "something else is not an empty list");
        check(plan(trip(bus.replace("'startTime':'2026", "'startTime':'x"))).get(0).walkOnly(), "a trip without a time is left out");

        java.util.List<Trip> many = plan(trip(leg("BUS", "9", "10:40", "10:50", 0, "")),
                trip(leg("BUS", "1", "09:50", "10:01", 0, "")), trip(leg("BUS", "2", "09:58", "10:10", 4, "")),
                trip(leg("BUS", "3", "10:05", "10:10", 0, ",'cancelled':true")), trip(leg("BUS", "4", "10:06", "10:10", 0, "")));
        String rows = show(Trip.rows(many, at));
        check(rows.startsWith("1 10:58 +4 bus 2 ") && rows.contains("|2 11:05 bus 3 cancelled|0 11:06 bus 4 ")
                && !rows.contains("bus 9"), "in order, gone ones left out: " + rows);
        String off = leg("BUS", "3", "10:05", "10:10", 0, ",'cancelled':true");
        check(show(Trip.rows(plan(trip(off), trip(off), trip(off), trip(train)), at)).contains("0 11:30 train "), "one that runs is always shown");

        String name = "Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogoch, Station Road (opposite the Old Post Office)";
        Trip far = plan(trip(walk, bus.replace("A BUS", name), train)).get(0);
        String all = far.heading() + "\n" + far.details();
        check(all.contains(name) && all.contains("platform 5b") && all.contains("platform 7") && all.contains("train Sprinter towards Far Away")
                && all.startsWith("11:05 \u2192 11:50, 45 min, 1 change") && all.contains("Walk 4 min to B WALK"), "details in full: " + all);
        check(plan(trip(bus.replace("}", ",'cancelled':true}"))).get(0).details().get(0).contains("CANCELLED"), "a stop that is passed by is cancelled");
        check("train".equals(Motis.mode("HIGHSPEED_RAIL")) && "metro".equals(Motis.mode("SUBWAY")) && "tram".equals(Motis.mode("TRAM"))
                && "aerial lift".equals(Motis.mode("AERIAL_LIFT")) && "ride".equals(Motis.mode("")), "words for the modes");
        check(Motis.time("2026-12-23T12:05:00+01:00") == at("12:05") && Motis.time("2026-12-23T11:05:00Z") == at("12:05")
                && Motis.time("soon") == 0, "times with a zone");

        String s = "{'type':'STOP','name':'Centraal Station','id':'nl_1','lat':52.1,'lon':5,'country':'nl','areas':"
                + "[{'name':'Nederland'},{'name':'Utrecht','default':true}]}";
        java.util.List<Trip.Stop> stops = Motis.stops(("[" + s + "," + s.replace("nl_1", "other") + "," + s.replace("'Utrecht'", "'Den Haag'")
                + ",{'name':'nowhere'},{'name':'" + name + "','id':'','lat':1,'lon':2.5}]").replace('\'', '"'));
        check(stops.size() == 3 && "Centraal Station, Utrecht, NL".equals(stops.get(0).full()) && "nl_1".equals(stops.get(0).id)
                && "Den Haag, NL".equals(stops.get(1).town) && name.equals(stops.get(2).full()), "stops with their town, each once");
        check(Trip.Stop.unpack(stops.get(0).pack()).same(stops.get(0)) && Trip.Stop.unpack(null) == null
                && Trip.Stop.unpack("a\nb") == null && Trip.Stop.unpack("a\nb\nc\nd\ne") == null, "a stop is kept and read back");

        Transport.Ride planned = ride("300", "11:40", 0, "12:00", false);
        planned.live = false;
        check("3 11:40 bus 300 arrives 12:00, no live time|".equals(show(Transport.bus(java.util.Arrays.asList(planned), at("11:30")))),
                "a standard bus without live time");
        java.util.List<Trip> std = Transport.trips(java.util.Arrays.asList(ride("300", "11:40", 2, "12:00", false)),
                java.util.Arrays.asList(ride("", "12:03", 0, "12:20", false), ride("", "12:08", 0, "12:25", false)), at("11:30"));
        check(std.get(0).heading().equals("11:42 \u2192 12:25, 43 min, 1 change"), "standard route in full: " + std.get(0).heading());
    }

    private static String pages(float room, float... widths) {
        StringBuilder sb = new StringBuilder();
        for (int[] p : Pages.pack(widths, 10, room)) sb.append(p[0]).append('-').append(p[1]).append(' ');
        return sb.toString();
    }

    /** One key on a stick that mutes itself, as the Mi TV Stick does. Returns its new state. */
    private static boolean key(MuteState m, boolean stick) {
        m.stickMutePressed(stick);
        m.settled(!stick);
        return !stick;
    }

    private static void mute() {
        MuteState m = new MuteState();
        boolean stick = key(m, false);
        check(m.isMuted(stick), "muted by the stick's own key");
        stick = key(m, stick);
        check(!m.isMuted(stick), "and on again");

        // quick presses, checked once after the last one
        m.stickMutePressed(false);
        m.stickMutePressed(true);
        m.settled(false);
        check(!m.isMuted(false), "two quick presses change nothing");
        m.stickMutePressed(false);
        m.stickMutePressed(true);
        m.stickMutePressed(false);
        m.settled(true);
        check(m.isMuted(true) && !m.isMuted(false), "three quick presses: only the stick's own state counts");

        // only the TV was told (F7)
        m = new MuteState();
        m.tvMutePressed();
        check(m.isMuted(false), "the TV alone is muted");
        m.tvMutePressed();
        check(!m.isMuted(false), "the TV alone is on again");
        m.tvMutePressed();
        m.volumePressed();
        check(!m.isMuted(false) && m.isMuted(true), "volume turns the TV's sound on; the stick's state is its own");
        m.tvMutePressed();
        stick = key(m, true);
        check(!m.isMuted(stick), "after a key on the stick itself, an old count for the TV is forgotten");

        // a stick that passes the key on to the TV and does not change
        m = new MuteState();
        m.stickMutePressed(false);
        m.settled(false);
        check(m.isMuted(false), "passed on to the TV: muted");
        m.stickMutePressed(false);
        m.settled(false);
        check(!m.isMuted(false), "passed on to the TV: on again");

        m.stickMutePressed(false);
        m.volumePressed();
        m.settled(false);
        check(!m.isMuted(false), "mute and at once volume: on");
    }

    private static void pages() {
        check(pages(100).isEmpty(), "no items, no pages");
        check("0-2 2-3 ".equals(pages(100, 40, 50, 30)), "exactly full is fine, the next goes on a new page");
        check("0-1 1-2 2-3 ".equals(pages(100, 40, 51, 60)), "nothing is squeezed in");
        check("0-1 1-2 2-4 ".equals(pages(100, 30, 250, 30, 30)), "one that is too wide is alone");
        java.util.Random r = new java.util.Random(1);
        for (int n = 0; n < 2000; n++) {
            float[] w = new float[r.nextInt(16)];
            for (int i = 0; i < w.length; i++) w[i] = 1 + r.nextInt(130);
            int at = 0;
            boolean ok = true;
            for (int[] p : Pages.pack(w, 10, 100)) {
                ok &= p[0] == at && p[1] > at;
                float sum = -10;
                for (int i = p[0]; i < p[1]; i++) sum += w[i] + 10;
                ok &= sum <= 100 || p[1] - p[0] == 1;
                at = p[1];
            }
            if (!ok || at != w.length) check(false, "every item once, in order, whole: " + java.util.Arrays.toString(w));
        }
        check(Pages.millis(10) == 6000 && Pages.millis(130) == 9750, "longer texts stay longer");
    }

    private static void transport() {
        check(at("11:00") == Transport.parse("2026-12-23T11:00:00+0100"), "Dutch time without and with a zone");
        check("11:00".equals(Transport.clock(at("11:00"))), "clock shows Dutch time");
        check(Transport.parse("") == 0 && Transport.parse(null) == 0, "no time is 0");

        java.util.List<Transport.Ride> buses = java.util.Arrays.asList(
                ride("356", "12:10", 0, "12:32", false),
                ride("300", "11:40", 0, "12:00", false),
                ride("300", "11:58", 4, "12:18", false),
                ride("300", "11:50", 0, "12:10", true),
                ride("171", "12:20", 0, "12:45", false));
        check("2 11:50 bus 300 cancelled|1 11:58 +4 bus 300 arrives 12:22|0 12:10 bus 356 arrives 12:32|"
                .equals(show(Transport.bus(buses, at("11:45")))), "buses in order, late and cancelled: "
                + show(Transport.bus(buses, at("11:45"))));
        check(show(Transport.bus(buses, at("11:51"))).startsWith("1 11:58"), "a cancelled bus goes when its time has passed");
        check(show(Transport.bus(buses, at("12:01"))).startsWith("1 11:58"), "a late bus stays until it leaves");
        check(Transport.bus(buses, at("13:00")).isEmpty(), "nothing left");

        java.util.List<Transport.Ride> off = java.util.Arrays.asList(ride("300", "11:50", 0, "12:10", true),
                ride("300", "11:52", 0, "12:10", true), ride("300", "11:54", 0, "12:10", true), buses.get(4));
        check(show(Transport.bus(off, at("11:45"))).contains("0 12:20 bus 171"), "one that runs is always shown");

        java.util.List<Transport.Ride> trains = java.util.Arrays.asList(
                ride("", "12:03", 0, "12:20", false), // too soon after the 12:00 bus
                ride("", "12:08", 0, "12:25", false),
                ride("", "12:27", 0, "12:44", true),
                ride("", "12:38", 2, "12:55", false));
        String rows = show(Transport.busAndTrain(buses, trains, at("11:30")));
        check(("0 11:40 bus 300 train 12:08 \u2192 12:25|2 11:50 bus 300 cancelled|"
                + "1 11:58 +4 bus 300 12:27 cancelled, 12:38 +2 \u2192 12:57|").equals(rows), "bus and train: " + rows);
        check(show(Transport.busAndTrain(buses, null, at("11:30"))).startsWith("0 11:40 bus 300 at Bijlmer 12:00|"), "without trains");
        check(show(Transport.busAndTrain(buses, trains, at("12:05"))).contains("bus 171 train time not known yet"),
                "a bus after the last known train");
    }
}
