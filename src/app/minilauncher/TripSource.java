package app.minilauncher;

import java.util.List;

/** Where travel times come from. The answers come on the main thread. */
interface TripSource {
    interface Found<T> {
        /** what is null when it did not work; then why says so in a few words. */
        void onFound(List<T> what, String why);
    }

    /** Stops and stations with this name. */
    void search(String text, Found<Trip.Stop> found);

    /** The next trips. */
    void trips(Trip.Stop from, Trip.Stop to, Found<Trip> found);

    /** Who gives the times, to show under them. */
    String credit();
}
