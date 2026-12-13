package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Iterator;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Prices and the change since the last close, for the markets bar under the news.
 * Currencies come from Frankfurter (European Central Bank rates, no key). Indices and gold come from
 * Yahoo Finance's public chart data, which can refuse requests when it is busy; a failed item says so.
 * Each item downloads on its own thread and is reported as soon as it arrives.
 */
final class Markets {
    interface Listener {
        /** item: index into LABEL. q.ok is false when the download failed. */
        void onQuote(int item, Quote q);
    }

    static final class Quote {
        final double price;
        /** Change since the previous close, in percent. */
        final double pct;
        final boolean ok;

        Quote(double price, double pct, boolean ok) {
            this.price = price;
            this.pct = pct;
            this.ok = ok;
        }
    }

    static final String[] LABEL = {
            "EUR = INR", "USD = INR", "NIFTY 50", "SENSEX", "DOW JONES",
            "S&P 500", "NASDAQ", "FTSE 100", "NIKKEI 225", "GOLD",
    };
    /** Currency items use Frankfurter (null here); the others use this Yahoo symbol. */
    private static final String[] SYMBOL = {
            null, null, "^NSEI", "^BSESN", "^DJI", "^GSPC", "^IXIC", "^FTSE", "^N225", "GC=F",
    };
    /** Shown when the user has not chosen otherwise. */
    static final boolean[] DEFAULT_ON = {
            true, true, true, true, true, true, true, true, true, true,
    };

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final long INDEX_GAP_MS = 1500;

    private Markets() {}

    /** Starts one download per wanted item. Returns how many were started. */
    static int fetch(final Listener l, boolean[] wanted) {
        int count = 0;
        for (boolean w : wanted) if (w) count++;
        if (count == 0) return 0;
        // One worker asks for the items in turn, with a pause between the index requests,
        // so the public quote service does not see a burst and answer "too many requests".
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                boolean first = true;
                for (int i = 0; i < LABEL.length; i++) {
                    if (!wanted[i]) continue;
                    if (!first && SYMBOL[i] != null) {
                        try {
                            Thread.sleep(INDEX_GAP_MS);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    first = false;
                    final int item = i;
                    final Quote q = load(item);
                    UI.post(new Runnable() {
                        @Override
                        public void run() {
                            l.onQuote(item, q);
                        }
                    });
                }
            }
        });
        return count;
    }

    private static Quote load(int item) {
        try {
            return SYMBOL[item] == null ? loadCurrency(item) : loadIndex(SYMBOL[item]);
        } catch (Exception e) {
            Log.w(Vpn.TAG, "market failed: " + LABEL[item] + " " + e);
            return new Quote(0, 0, false);
        }
    }

    /** The last two days of ECB rates: today's price and the change from the day before. */
    private static Quote loadCurrency(int item) throws Exception {
        String from = item == 0 ? "EUR" : "USD";
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -10);
        String start = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
        JSONObject rates = new JSONObject(Net.readText(
                "https://api.frankfurter.dev/v1/" + start + "..?from=" + from + "&to=INR"))
                .getJSONObject("rates");
        TreeMap<String, Double> byDay = new TreeMap<>();
        for (Iterator<String> it = rates.keys(); it.hasNext(); ) {
            String day = it.next();
            byDay.put(day, rates.getJSONObject(day).getDouble("INR"));
        }
        if (byDay.size() < 2) return new Quote(0, 0, false);
        double last = byDay.lastEntry().getValue();
        double prev = byDay.lowerEntry(byDay.lastKey()).getValue();
        return new Quote(last, change(last, prev), true);
    }

    /** Today's price and the previous close, from the one-day chart. */
    private static Quote loadIndex(String symbol) throws Exception {
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/"
                + URLEncoder.encode(symbol, "UTF-8") + "?range=1d&interval=1d";
        JSONArray result = new JSONObject(Net.readText(url)).getJSONObject("chart").getJSONArray("result");
        JSONObject meta = result.getJSONObject(0).getJSONObject("meta");
        double price = meta.getDouble("regularMarketPrice");
        double prev = meta.getDouble("chartPreviousClose");
        return new Quote(price, change(price, prev), true);
    }

    private static double change(double now, double before) {
        return before == 0 ? 0 : (now - before) / before * 100.0;
    }

    /** "1,234.50" for indices, "100.00" for currencies. */
    static String price(int item, double v) {
        return SYMBOL[item] == null ? String.format(Locale.US, "%.2f", v) : String.format(Locale.US, "%,.2f", v);
    }
}
