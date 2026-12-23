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
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prices and the change since the last close, for the markets bar under the news: whatever the user typed there.
 * Two currencies ("EUR = INR", "usd/eur") come from Frankfurter (European Central Bank rates, no key). Everything
 * else comes from Yahoo Finance's public data, which can refuse requests when it is busy; a failed item says so.
 * A name that is not in LABEL is first looked up there, so "Apple" becomes AAPL.
 */
final class Markets {
    interface Listener {
        /** item: as the user typed it. */
        void onQuote(String item, Quote q);
    }

    static final class Quote {
        static final int OK = 0, FAILED = 1, UNKNOWN = 2;
        final int state;
        final String label;
        final String price;
        /** Change since the previous close, in percent. */
        final double pct;

        Quote(String label, String price, double pct) {
            this.state = OK;
            this.label = label;
            this.price = price;
            this.pct = pct;
        }

        Quote(String label, int state) {
            this.state = state;
            this.label = label;
            this.price = "";
            this.pct = 0;
        }
    }

    /** Shown until the user types something else. */
    static final String[] LABEL = {
            "EUR = INR", "USD = INR", "NIFTY 50", "SENSEX", "DOW JONES",
            "S&P 500", "NASDAQ", "FTSE 100", "NIKKEI 225", "GOLD",
    };
    /** The Yahoo symbol of each; null for currencies. */
    private static final String[] SYMBOL = {
            null, null, "^NSEI", "^BSESN", "^DJI", "^GSPC", "^IXIC", "^FTSE", "^N225", "GC=F",
    };

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final long INDEX_GAP_MS = 1500;
    /** Names already looked up. An empty symbol means that there is no such thing. */
    private static final ConcurrentHashMap<String, String> FOUND = new ConcurrentHashMap<String, String>();

    private Markets() {}

    /** Downloads the items one after the other and reports each as soon as it arrives. */
    static void fetch(final Listener l, final List<String> items) {
        // One worker asks for the items in turn, with a pause between the Yahoo requests,
        // so the public quote service does not see a burst and answer "too many requests".
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                boolean first = true;
                for (final String item : items) {
                    if (!first && Items.currencies(item) == null) {
                        try {
                            Thread.sleep(INDEX_GAP_MS);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    first = false;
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
    }

    private static Quote load(String item) {
        String label = item.toUpperCase(Locale.ROOT);
        try {
            String[] pair = Items.currencies(item);
            if (pair != null) return loadCurrency(pair[0], pair[1]);
            for (int i = 0; i < LABEL.length; i++) {
                if (LABEL[i].equals(label)) return loadSymbol(label, SYMBOL[i]);
            }
            String symbol = FOUND.get(label);
            if (symbol == null) {
                symbol = search(item);
                FOUND.put(label, symbol);
            }
            if (symbol.length() == 0) return new Quote(label, Quote.UNKNOWN);
            return loadSymbol(symbol.equals(label) ? label : label + " (" + symbol + ")", symbol);
        } catch (Exception e) {
            Log.w(Vpn.TAG, "market failed: " + item + " " + e);
            return new Quote(label, Quote.FAILED);
        }
    }

    /** The best match for a name, or an empty text. */
    private static String search(String name) throws Exception {
        JSONArray found = new JSONObject(Net.readText("https://query1.finance.yahoo.com/v1/finance/search?quotesCount=1"
                + "&newsCount=0&q=" + URLEncoder.encode(name, "UTF-8"))).getJSONArray("quotes");
        return found.length() == 0 ? "" : found.getJSONObject(0).optString("symbol", "");
    }

    /** The last two days of ECB rates: today's price and the change from the day before. */
    private static Quote loadCurrency(String from, String to) throws Exception {
        String label = from + " = " + to;
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -10);
        String start = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
        JSONObject rates;
        try {
            rates = new JSONObject(Net.readText("https://api.frankfurter.dev/v1/" + start + "..?from=" + from + "&to=" + to))
                    .getJSONObject("rates");
        } catch (Net.HttpError e) {
            if (e.code == 404 || e.code == 422) return new Quote(label, Quote.UNKNOWN); // no such currency
            throw e;
        }
        TreeMap<String, Double> byDay = new TreeMap<>();
        for (Iterator<String> it = rates.keys(); it.hasNext(); ) {
            String day = it.next();
            byDay.put(day, rates.getJSONObject(day).getDouble(to));
        }
        if (byDay.size() < 2) return new Quote(label, Quote.FAILED);
        double last = byDay.lastEntry().getValue();
        double prev = byDay.lowerEntry(byDay.lastKey()).getValue();
        return new Quote(label, String.format(Locale.US, last < 1 ? "%.4f" : "%.2f", last), change(last, prev));
    }

    /** Today's price and the previous close, from the one-day chart. */
    private static Quote loadSymbol(String label, String symbol) throws Exception {
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/"
                + URLEncoder.encode(symbol, "UTF-8") + "?range=1d&interval=1d";
        JSONArray result = new JSONObject(Net.readText(url)).getJSONObject("chart").getJSONArray("result");
        JSONObject meta = result.getJSONObject(0).getJSONObject("meta");
        double price = meta.getDouble("regularMarketPrice");
        double prev = meta.getDouble("chartPreviousClose");
        return new Quote(label, String.format(Locale.US, "%,.2f", price), change(price, prev));
    }

    private static double change(double now, double before) {
        return before == 0 ? 0 : (now - before) / before * 100.0;
    }
}
