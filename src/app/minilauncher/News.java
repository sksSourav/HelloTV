package app.minilauncher;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Headlines for the news bar on Home, for the topics the user typed there.
 * A few well-known topics have their own newspaper feed. Every other topic is looked up in Google News, whose feeds
 * are for personal, non-commercial use in a feed reader. Nothing needs a key. Downloads run on a background thread;
 * the result comes back on the UI thread.
 */
final class News {
    interface Listener {
        /** topic: as the user typed it. headlines: up to MAX titles. ok is false when the download failed. */
        void onTopic(String topic, String[] headlines, boolean ok);
    }

    /** Topics with their own feed. */
    static final String[] NAMES = {"World", "Top stories", "India", "Netherlands", "Business", "Tech", "Sport"};
    private static final String[] URLS = {
            "https://feeds.bbci.co.uk/news/world/rss.xml",
            "https://feeds.bbci.co.uk/news/rss.xml",
            "https://timesofindia.indiatimes.com/rssfeedstopstories.cms",
            "https://www.dutchnews.nl/feed/",
            "https://feeds.bbci.co.uk/news/business/rss.xml",
            "https://feeds.bbci.co.uk/news/technology/rss.xml",
            "https://feeds.bbci.co.uk/sport/rss.xml",
    };
    /** Which of NAMES are shown until the user types something. */
    static final boolean[] DEFAULT_ON = {true, false, true, true, false, false, false};
    private static final int MAX = 10;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private News() {}

    static String address(String topic) throws java.io.UnsupportedEncodingException {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equalsIgnoreCase(topic)) return URLS[i];
        return "https://news.google.com/rss/search?hl=en-US&gl=US&ceid=US:en&q=" + URLEncoder.encode(topic, "UTF-8");
    }

    /** Starts one download per topic; each result is reported as soon as it arrives. */
    static void fetch(final Listener l, List<String> topics) {
        for (final String topic : topics) {
            Net.POOL.execute(new Runnable() {
                @Override
                public void run() {
                    final String[] titles = load(topic);
                    UI.post(new Runnable() {
                        @Override
                        public void run() {
                            l.onTopic(topic,
                                    titles == null ? new String[] {"news unavailable"}
                                            : titles.length == 0 ? new String[] {"no news found"} : titles,
                                    titles != null);
                        }
                    });
                }
            });
        }
    }

    /** Reads the <title> of each <item> in an RSS feed. Null when the download failed. */
    private static String[] load(String topic) {
        HttpURLConnection con = null;
        try {
            con = Net.open(address(topic));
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
            Log.w(Vpn.TAG, "news failed: " + topic + " " + e);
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
