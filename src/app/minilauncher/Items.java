package app.minilauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The lists that the user types on Home, with commas between the items. Plain Java, so it can be tested on a computer. */
final class Items {
    /** More would make the bars take too long to come round. */
    static final int MAX = 15;
    private static final Pattern PAIR = Pattern.compile("([A-Za-z]{3})\\s*[=/]\\s*([A-Za-z]{3})");

    private Items() {}

    /** Trimmed, without empty or repeated items. */
    static List<String> split(String typed) {
        List<String> out = new ArrayList<String>();
        for (String part : typed.split("[,;\\n]")) {
            String item = part.trim().replaceAll("\\s+", " ");
            boolean known = item.length() == 0;
            for (String o : out) known |= o.equalsIgnoreCase(item);
            if (!known && out.size() < MAX) out.add(item);
        }
        return out;
    }

    static String join(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String i : items) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(i);
        }
        return sb.toString();
    }

    /** {"EUR", "INR"} for "eur = inr" or "EUR/INR"; null for anything else. */
    static String[] currencies(String item) {
        Matcher m = PAIR.matcher(item.trim());
        if (!m.matches()) return null;
        return new String[] {m.group(1).toUpperCase(Locale.ROOT), m.group(2).toUpperCase(Locale.ROOT)};
    }
}
