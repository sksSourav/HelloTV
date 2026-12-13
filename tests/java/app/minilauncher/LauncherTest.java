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

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) System.exit(1);
    }
}
