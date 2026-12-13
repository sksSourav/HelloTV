package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;

/**
 * Headlines for the news bar on Home: world, India, and the Netherlands.
 * Each source is a public English-language RSS feed that needs no key. Downloads run on a background thread;
 * the result comes back on the UI thread.
 */
final class News {
    interface Listener {
        /** source: index into NAMES. headlines: up to MAX titles. ok is false when the download failed. */
        void onSource(int source, String[] headlines, boolean ok);
    }

    static final String[] NAMES = {"WORLD", "TOP STORIES", "INDIA", "NETHERLANDS", "BUSINESS", "TECH", "SPORT"};
    private static final String[] URLS = {
            "https://feeds.bbci.co.uk/news/world/rss.xml",
            "https://feeds.bbci.co.uk/news/rss.xml",
            "https://timesofindia.indiatimes.com/rssfeedstopstories.cms",
            "https://www.dutchnews.nl/feed/",
            "https://feeds.bbci.co.uk/news/business/rss.xml",
            "https://feeds.bbci.co.uk/news/technology/rss.xml",
            "https://feeds.bbci.co.uk/sport/rss.xml",
    };
    /** Sources shown when the user has not chosen otherwise. Same order as NAMES. */
    static final boolean[] DEFAULT_ON = {true, false, true, true, false, false, false};
    private static final int MAX = 10;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private News() {}

    /** Starts one download per wanted source; each result is reported as soon as it arrives. */
    static void fetch(final Listener l, boolean[] wanted) {
        for (int i = 0; i < URLS.length; i++) {
            if (!wanted[i]) continue;
            final int source = i;
            Net.POOL.execute(new Runnable() {
                @Override
                public void run() {
                    final String[] titles = load(URLS[source]);
                    UI.post(new Runnable() {
                        @Override
                        public void run() {
                            l.onSource(source,
                                    titles == null ? new String[] {"news unavailable"} : titles,
                                    titles != null);
                        }
                    });
                }
            });
        }
    }

    /** Reads the <title> of each <item> in an RSS feed. Null when the download failed. */
    private static String[] load(String address) {
        HttpURLConnection con = null;
        try {
            con = Net.open(address);
            XmlPullParser p = Xml.newPullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            p.setInput(con.getInputStream(), null);

            List<String> titles = new ArrayList<>();
            boolean inItem = false;
            int ev = p.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT && titles.size() < MAX) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    if ("item".equals(tag)) {
                        inItem = true;
                    } else if (inItem && "title".equals(tag)) {
                        String t = clean(p.nextText());
                        if (t.length() > 0) titles.add(t);
                    }
                } else if (ev == XmlPullParser.END_TAG && "item".equals(p.getName())) {
                    inItem = false;
                }
                ev = p.next();
            }
            return titles.toArray(new String[0]);
        } catch (Exception e) {
            Log.w(Vpn.TAG, "news failed: " + address + " " + e);
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** One line: trims and collapses white space. */
    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
}
