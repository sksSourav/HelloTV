package app.minilauncher;

import java.util.ArrayList;
import java.util.List;

/** Divides the items of a bar over pages, so that every page shows whole items only. Plain Java, so it can be tested on a computer. */
final class Pages {
    private Pages() {}

    /**
     * widths: of each item. gap: between two items on a page. room: width of the bar.
     * Returns {first, after last} for each page. An item wider than the bar gets a page of its own (it is wrapped there).
     */
    static List<int[]> pack(float[] widths, float gap, float room) {
        List<int[]> out = new ArrayList<int[]>();
        int from = 0;
        float used = 0;
        for (int i = 0; i < widths.length; i++) {
            if (i > from && used + gap + widths[i] > room) {
                out.add(new int[] {from, i});
                from = i;
            }
            used = i == from ? widths[i] : used + gap + widths[i];
        }
        if (widths.length > from) out.add(new int[] {from, widths.length});
        return out;
    }

    /** How long a page stays, so that there is time to read it. */
    static long millis(int letters) {
        return Math.max(6000, 75L * letters);
    }
}
