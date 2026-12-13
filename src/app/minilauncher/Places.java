package app.minilauncher;

/**
 * The places the user can pick on Home: the two clocks beside the calendar, and the four weather tiles.
 * Plain Java, so it can be tested on a computer. An index into these arrays is what Prefs stores.
 */
final class Places {
    private Places() {}

    /** Clock choices: label shown above the time, and the time zone it follows. */
    static final String[] CLOCK_LABEL = {
            "NETHERLANDS", "INDIA", "UK", "GERMANY", "FRANCE",
            "NEW YORK", "LOS ANGELES", "DUBAI", "SINGAPORE", "JAPAN", "SYDNEY",
    };
    static final String[] CLOCK_ZONE = {
            "Europe/Amsterdam", "Asia/Kolkata", "Europe/London", "Europe/Berlin", "Europe/Paris",
            "America/New_York", "America/Los_Angeles", "Asia/Dubai", "Asia/Singapore", "Asia/Tokyo",
            "Australia/Sydney",
    };
    /** Default clocks: left and right of the calendar. */
    static final int[] CLOCK_DEFAULT = {0, 1};

    /** Weather choices: label and coordinates for Open-Meteo. */
    static final String[] WEATHER_LABEL = {
            "AMSTELVEEN", "UTRECHT", "AMSTERDAM", "ROTTERDAM", "BALANGIR, ODISHA", "CHANDIGARH",
            "NEW DELHI", "MUMBAI", "BENGALURU", "LONDON", "NEW YORK", "DUBAI", "BERLIN", "PARIS",
            "SYDNEY", "SINGAPORE", "TOKYO",
    };
    static final double[] WEATHER_LAT = {
            52.3081, 52.0907, 52.3676, 51.9244, 20.7144, 30.7333,
            28.6139, 19.0760, 12.9716, 51.5074, 40.7128, 25.2048, 52.5200, 48.8566,
            -33.8688, 1.3521, 35.6762,
    };
    static final double[] WEATHER_LON = {
            4.8610, 5.1214, 4.9041, 4.4777, 83.4897, 76.7794,
            77.2090, 72.8777, 77.5946, -0.1278, -74.0060, 55.2708, 13.4050, 2.3522,
            151.2093, 103.8198, 139.6503,
    };
    /** Default weather tiles, left column top and bottom, then right column top and bottom. */
    static final int[] WEATHER_DEFAULT = {0, 1, 4, 5};
    static final int WEATHER_SLOTS = 4;
}
