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

    private static String pages(float room, float... widths) {
        StringBuilder sb = new StringBuilder();
        for (int[] p : Pages.pack(widths, 10, room)) sb.append(p[0]).append('-').append(p[1]).append(' ');
        return sb.toString();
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
