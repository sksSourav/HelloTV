package app.minilauncher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Locale;

/**
 * The Home screen.
 * Top left: VPN switch, Apps, Settings. Top middle: the two clocks. Top right: network, IP, RAM.
 * Middle: pinned apps. Bottom: three months with arrows, the current month in the centre.
 * The 1-second tick (clocks excepted) only runs while this screen is visible.
 */
public class MainActivity extends Activity {
    private static final long TICK_MS = 1000;
    private static final long RETRY_MS = 20000;
    private static final int MAX_ATTEMPTS = 5;
    private static final long WALLPAPER_MS = 15 * 60 * 1000;
    private static final float WALLPAPER_ALPHA = 0.18f;
    private static final int TOP_HEIGHT_DP = 30;
    private static final int CALENDAR_HEIGHT_DP = 220;
    /** Width of each side column (currency and weather boxes) beside the pinned apps. */
    private static final int SIDE_DP = 150;
    private static final long FEEDS_MS = 15 * 60 * 1000;
    private static final long NEWS_MS = 30 * 60 * 1000;
    /** When a side-box or news download failed, try again after this long. */
    private static final long FEED_RETRY_MS = 20 * 1000;
    /** Side length of the Wi-Fi QR code in the top-right box. */
    private static final int QR_DP = 64;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Set in onDestroy. Downloads that finish after this must not touch the views. */
    private volatile boolean destroyed;
    private final SpeedMeter meter = new SpeedMeter();
    private Prefs prefs;

    private ImageView wallpaper;
    private LinearLayout vpnBtn;
    private TextView vpnIcon;
    private TextView ramView, netView, ipView, pinHint;
    private TextView rateView;
    private final TextView[] weatherViews = new TextView[Feeds.CITY_NAMES.length];
    private WifiQr wifiQr;
    private long lastFeeds;
    private long feedsWait = FEEDS_MS;
    private int feedsPending; // downloads still running for the side boxes
    private boolean feedsFailed;
    private TextView newsView;
    private long lastNews;
    private long newsWait = NEWS_MS;
    private int newsPending; // news downloads still running
    private boolean newsFailed;
    private final String[][] news = new String[News.NAMES.length][];
    private LinearLayout appsBtn, gearBtn, pinRow;
    private MonthView monthL, monthC, monthR;
    private TextClock inTime, inDate, nlTime, nlDate;

    private int vpnColor = Ui.RED;
    private long lastAttempt;
    private int attempts;
    private long lastWallpaper;
    private boolean wallpaperBusy;
    private int lastDay = -1;
    private int calCenter; // months from now shown in the centre card

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            onTick();
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        setContentView(build());
        appsBtn.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        wifiQr.setNetwork(prefs.wifiSsid(), prefs.wifiPass());
        wifiQr.setVisibility(prefs.wifiQrOn() && wifiQr.hasCode() ? View.VISIBLE : View.GONE);
        VpnOverlay.show(this, false);
        // Remember where the VPN icon is drawn, so the icon over other apps appears in the same place.
        vpnBtn.post(new Runnable() {
            @Override
            public void run() {
                int[] xy = new int[2];
                vpnBtn.getLocationOnScreen(xy);
                prefs.setVpnPos(xy[0], xy[1]);
            }
        });
        applyClockFormat();
        refreshPins();
        showMonths();
        if (prefs.wallpaperOn()) {
            loadWallpaperIfDue();
        } else {
            wallpaper.setImageDrawable(null);
        }
        attempts = 0;
        lastAttempt = 0;
        meter.reset();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        VpnOverlay.show(this, true);
        // Note whether YouTube was playing as the launcher leaves the front.
        super.onPause();
    }

    /** A Home launcher has nowhere to go back to. */
    @Override
    public void onBackPressed() {
    }

    // ---------------------------------------------------------------- UI

    private View build() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);

        wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaper.setAlpha(WALLPAPER_ALPHA);
        frame.addView(wallpaper, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(20), dp(48), dp(16));
        frame.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.addView(topBar(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // news: one headline box each for the world, India and the Netherlands
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(4);
        nlp.bottomMargin = dp(4);
        root.addView(newsRow(), nlp);

        // middle: pinned apps take the space that is left
        LinearLayout pinBox = new LinearLayout(this);
        pinBox.setOrientation(LinearLayout.VERTICAL);
        pinBox.setGravity(Gravity.CENTER);
        pinRow = new LinearLayout(this);
        pinRow.setOrientation(LinearLayout.HORIZONTAL);
        pinRow.setGravity(Gravity.CENTER);
        pinBox.addView(pinRow, wrap());
        pinHint = new TextView(this);
        pinHint.setText("Long-press an app in Apps to pin it here");
        pinHint.setTextColor(Ui.DIM);
        pinHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pinBox.addView(pinHint, wrap());
        rateView = new TextView(this);
        for (int i = 0; i < weatherViews.length; i++) weatherViews[i] = new TextView(this);
        LinearLayout leftCol = sideColumn(
                infoBox("LIVE RATE", rateView),
                infoBox("AMSTELVEEN", weatherViews[0]),
                infoBox("UTRECHT", weatherViews[1]));
        LinearLayout rightCol = sideColumn(
                infoBox("BALANGIR, ODISHA", weatherViews[2]),
                infoBox("CHANDIGARH", weatherViews[3]));
        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        middle.setGravity(Gravity.CENTER_VERTICAL);
        middle.addView(leftCol, new LinearLayout.LayoutParams(dp(SIDE_DP), LinearLayout.LayoutParams.WRAP_CONTENT));
        middle.addView(pinBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        middle.addView(rightCol, new LinearLayout.LayoutParams(dp(SIDE_DP), LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(middle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(calendarRow(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(CALENDAR_HEIGHT_DP)));

        styleVpn();
        return frame;
    }

    /**
     * Left: VPN, Apps, Settings. Right: network, IP, RAM. Middle: clocks.
     * The clocks sit in their own layer, centred on the screen, so the edges can change width without moving them.
     */
    private FrameLayout topBar() {
        FrameLayout top = new FrameLayout(this);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.HORIZONTAL);
        left.setGravity(Gravity.CENTER_VERTICAL);

        // the word VPN in a box the same size as Apps and Settings; its colour shows the state
        vpnIcon = new TextView(this);
        vpnIcon.setText("VPN");
        vpnIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        vpnIcon.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        vpnIcon.setGravity(Gravity.CENTER);
        vpnIcon.setSingleLine(true);
        vpnBtn = squareButton(vpnIcon, TOP_HEIGHT_DP);
        vpnBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleVpn();
            }
        });
        vpnBtn.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                openWireGuard();
                return true;
            }
        });
        vpnBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                styleVpn();
            }
        });
        left.addView(vpnBtn, squareLp(0));

        appsBtn = squareButton(new Icons.Glyph(this), 12);
        appsBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                Ui.setBg(appsBtn, Ui.box(MainActivity.this, hasFocus));
            }
        });
        appsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppsActivity.class));
            }
        });
        left.addView(appsBtn, squareLp(10));

        gearBtn = squareButton(new Icons.Gear(this), 13);
        gearBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                Ui.setBg(gearBtn, Ui.box(MainActivity.this, hasFocus));
            }
        });
        gearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        left.addView(gearBtn, squareLp(10));
        top.addView(left, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout clocks = new LinearLayout(this);
        clocks.setOrientation(LinearLayout.HORIZONTAL);
        clocks.setGravity(Gravity.CENTER);
        inTime = clockText(40, Ui.TEXT, "Asia/Kolkata");
        inDate = clockText(12, Ui.DIM, "Asia/Kolkata");
        nlTime = clockText(40, Ui.TEXT, "Europe/Amsterdam");
        nlDate = clockText(12, Ui.DIM, "Europe/Amsterdam");
        clocks.addView(clockBlock("NETHERLANDS", nlTime, nlDate));
        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(1), dp(64));
        dlp.leftMargin = dp(32);
        dlp.rightMargin = dp(32);
        clocks.addView(divider, dlp);
        clocks.addView(clockBlock("INDIA", inTime, inDate));
        top.addView(clocks, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.END);
        netView = statText(Ui.TEXT);
        ramView = statText(Ui.DIM);
        ipView = statText(Ui.DIM);
        text.addView(netView, wrap());
        text.addView(ipView, wrap());
        text.addView(ramView, wrap());

        wifiQr = new WifiQr(this);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.HORIZONTAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setPadding(dp(10), dp(6), dp(10), dp(6));
        right.setBackground(flatBorder());
        right.addView(text, wrap());
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(dp(QR_DP), dp(QR_DP));
        qlp.leftMargin = dp(12);
        right.addView(wifiQr, qlp);
        top.addView(right, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));
        return top;
    }

    /** Three month cards. Click the left card to go back a month, the right card to go forward. */
    private LinearLayout calendarRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        monthL = new MonthView(this);
        monthC = new MonthView(this);
        monthR = new MonthView(this);
        monthL.setFocusable(true);
        monthL.setClickable(true);
        monthL.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calCenter--;
                showMonths();
            }
        });
        monthC.setFocusable(true);
        monthC.setClickable(true);
        monthC.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calCenter = 0; // back to this month
                showMonths();
            }
        });
        monthR.setFocusable(true);
        monthR.setClickable(true);
        monthR.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calCenter++;
                showMonths();
            }
        });
        // Left and Right on the remote scroll the calendar back and forward, without limit.
        View.OnKeyListener scroll = new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    calCenter--;
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    calCenter++;
                } else {
                    return false;
                }
                showMonths();
                return true;
            }
        };
        monthL.setOnKeyListener(scroll);
        monthC.setOnKeyListener(scroll);
        monthR.setOnKeyListener(scroll);
        row.addView(monthL, monthLp());
        row.addView(monthC, monthLp());
        row.addView(monthR, monthLp());
        return row;
    }

    private LinearLayout.LayoutParams monthLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        return lp;
    }

    private void showMonths() {
        monthL.setMonth(calCenter - 1, false);
        monthC.setMonth(calCenter, true);
        monthR.setMonth(calCenter + 1, false);
    }

    /** A round-cornered square the same height as the VPN switch, holding one icon. */
    private LinearLayout squareButton(View icon, int iconDp) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.addView(icon, new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));
        Ui.setBg(b, Ui.box(this, false));
        return b;
    }

    private LinearLayout.LayoutParams squareLp(int leftMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(TOP_HEIGHT_DP), dp(TOP_HEIGHT_DP));
        lp.leftMargin = dp(leftMarginDp);
        return lp;
    }

    private TextView statText(int color) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        t.setTypeface(Typeface.MONOSPACE);
        t.setGravity(Gravity.END);
        t.setText("-");
        return t;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private TextClock clockText(float sp, int color, String zone) {
        TextClock c = new TextClock(this);
        c.setTimeZone(zone);
        c.setTextColor(color);
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        c.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        c.setGravity(Gravity.CENTER);
        c.setIncludeFontPadding(false);
        return c;
    }

    /** One city in a rounded border, the same border style as the month cards. */
    /** Corners like the calendar cards: a rounded rectangle, not a pill. Used by the side boxes. */
    private GradientDrawable flatBorder() {
        GradientDrawable border = new GradientDrawable();
        border.setCornerRadius(dp(14));
        border.setStroke(dp(1), 0x55FFFFFF);
        return border;
    }

    /** The rounded outline shared by the clocks and the network box. */
    private GradientDrawable roundBorder() {
        GradientDrawable border = new GradientDrawable();
        border.setCornerRadius(dp(24));
        border.setStroke(dp(1), 0x55FFFFFF);
        return border;
    }

    /** A rounded box with a small label above one value line. */
    private LinearLayout infoBox(String label, TextView value) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(10), dp(4), dp(10), dp(4));
        box.setBackground(flatBorder());
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextColor(Ui.DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        name.setLetterSpacing(0.1f);
        box.addView(name);
        value.setTextColor(Ui.TEXT);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        value.setSingleLine(true);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        value.setText("loading...");
        box.addView(value);
        return box;
    }

    /** Boxes stacked with a little space between them. */
    private LinearLayout sideColumn(View... boxes) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        for (View b : boxes) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(3);
            lp.bottomMargin = dp(3);
            col.addView(b, lp);
        }
        return col;
    }

    private LinearLayout clockBlock(String city, TextClock time, TextClock date) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(14), dp(6), dp(14), dp(6));
        col.setBackground(roundBorder());

        TextView name = new TextView(this);
        name.setText(city);
        name.setTextColor(Ui.DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        name.setLetterSpacing(0.15f);
        name.setGravity(Gravity.CENTER);
        name.setMinWidth(dp(150));
        col.addView(name);
        col.addView(time, wrap());
        col.addView(date);
        return col;
    }

    private void applyClockFormat() {
        String t = prefs.clock24() ? "HH:mm" : "h:mm a";
        String d = "EEE, d MMM";
        TextClock[] times = {inTime, nlTime};
        for (TextClock c : times) {
            c.setFormat12Hour(t);
            c.setFormat24Hour(t);
        }
        TextClock[] dates = {inDate, nlDate};
        for (TextClock c : dates) {
            c.setFormat12Hour(d);
            c.setFormat24Hour(d);
        }
    }

    // ---------------------------------------------------------------- pinned apps

    private void refreshPins() {
        pinRow.removeAllViews();
        for (ComponentName cn : Pins.list(this)) {
            pinRow.addView(pinTile(cn), wrap());
        }
        pinHint.setVisibility(pinRow.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private View pinTile(final ComponentName cn) {
        PackageManager pm = getPackageManager();
        final LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setFocusable(true);
        t.setClickable(true);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(Pins.icon(pm, cn));
        t.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView name = new TextView(this);
        name.setText(Pins.label(pm, cn));
        name.setTextColor(Ui.TEXT);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(116), LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(6);
        t.addView(name, nlp);

        Ui.setBg(t, Ui.ring(this, 16, Color.TRANSPARENT, false));
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                Ui.setBg(t, Ui.ring(MainActivity.this, 16, Color.TRANSPARENT, hasFocus));
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launch(cn);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                toast(Pins.toggle(MainActivity.this, cn));
                refreshPins();
                return true;
            }
        });
        return t;
    }

    private void launch(ComponentName cn) {
        Intent i = Pins.intent(getPackageManager(), cn);
        if (i == null) {
            toast("Can't open " + Pins.label(getPackageManager(), cn));
            return;
        }
        startActivity(i);
    }

    // ---------------------------------------------------------------- wallpaper

    /** Starts a download when none has been made yet or the last one is 15 minutes old. */
    /** Fetches the currency rate and the weather every 15 minutes. */
    /** One full-width bar of headlines that scrolls from right to left, world, India, then the Netherlands. */
    private LinearLayout newsRow() {
        newsView = new TextView(this);
        newsView.setText("loading news...");
        newsView.setTextColor(Ui.TEXT);
        newsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        newsView.setSingleLine(true);
        newsView.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        newsView.setMarqueeRepeatLimit(-1); // scroll forever
        newsView.setHorizontallyScrolling(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(8));
        bar.setBackground(flatBorder());
        bar.addView(newsView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    /** Joins the headlines into one line: WORLD: ... | INDIA: ... | NETHERLANDS: ... */
    private static String newsLine(String[][] headlines) {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (int i = 0; i < headlines.length; i++) {
            if (headlines[i] == null) continue;
            any = true;
            for (String h : headlines[i]) {
                sb.append(News.NAMES[i]).append(": ").append(h).append("   |   ");
            }
        }
        return any ? sb.toString() : "loading news...";
    }

    private void loadNewsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (newsPending > 0 || (lastNews != 0 && now - lastNews < newsWait)) return;
        newsPending = News.NAMES.length;
        newsFailed = false;
        lastNews = now;
        News.fetch(new News.Listener() {
            @Override
            public void onSource(int source, String[] headlines, boolean ok) {
                if (destroyed) return;
                news[source] = headlines;
                newsView.setText(newsLine(news));
                newsView.setSelected(true); // starts the scroll
                if (!ok) newsFailed = true;
                if (--newsPending == 0) newsWait = newsFailed ? FEED_RETRY_MS : NEWS_MS;
            }
        });
    }

    private void loadFeedsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (feedsPending > 0 || (lastFeeds != 0 && now - lastFeeds < feedsWait)) return;
        feedsPending = 1 + Feeds.CITY_NAMES.length;
        feedsFailed = false;
        lastFeeds = now;
        Feeds.fetch(new Feeds.Listener() {
            @Override
            public void onRate(String text, boolean ok) {
                if (destroyed) return;
                rateView.setText(text);
                feedDone(ok);
            }

            @Override
            public void onWeather(int city, String text, boolean ok) {
                if (destroyed) return;
                weatherViews[city].setText(text);
                feedDone(ok);
            }
        });
    }

    /** Counts one finished side-box download. If any failed, the next try comes soon. */
    private void feedDone(boolean ok) {
        if (!ok) feedsFailed = true;
        if (--feedsPending == 0) feedsWait = feedsFailed ? FEED_RETRY_MS : FEEDS_MS;
    }

    private void loadWallpaperIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (!prefs.wallpaperOn() || wallpaperBusy || (lastWallpaper != 0 && now - lastWallpaper < WALLPAPER_MS)) {
            return;
        }
        wallpaperBusy = true;
        lastWallpaper = now;
        Wallpaper.fetch(new Wallpaper.Callback() {
            @Override
            public void onWallpaper(Bitmap b) {
                wallpaperBusy = false;
                if (destroyed) return;
                if (b != null && prefs.wallpaperOn()) wallpaper.setImageBitmap(b);
            }
        });
    }

    // ---------------------------------------------------------------- VPN

    private void styleVpn() {
        Ui.setBg(vpnBtn, Ui.box(this, vpnBtn.isFocused()));
        vpnIcon.setTextColor(vpnColor);
    }

    private void toggleVpn() {
        boolean up = Vpn.isUp(this);
        long now = SystemClock.elapsedRealtime();
        boolean connecting = prefs.wantVpn() && !up && attempts > 0 && attempts < MAX_ATTEMPTS
                && now - lastAttempt < RETRY_MS;
        setVpn(!(up || connecting));
    }

    private void setVpn(boolean on) {
        prefs.setWantVpn(on);
        if (on && prefs.tunnel().length() == 0 && Vpn.installed(this)) {
            toast("No tunnel name set - opening WireGuard. Set it with install.sh --tunnel NAME");
            openWireGuard();
            return;
        }
        String err = Vpn.send(this, prefs.tunnel(), on);
        if (err != null) {
            toast(err);
            attempts = MAX_ATTEMPTS;
        } else {
            attempts = on ? 1 : 0;
            lastAttempt = SystemClock.elapsedRealtime();
            checkVpnResponse(on);
        }
        refreshVpnState(Vpn.isUp(this));
    }

    /** The WireGuard TV app ignores remote commands, so say so instead of failing silently. */
    private void checkVpnResponse(final boolean on) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (Vpn.isUp(MainActivity.this) != on) {
                    toast("WireGuard did not " + (on ? "start" : "stop") + " \"" + prefs.tunnel()
                            + "\". Hold the VPN button to open WireGuard and switch it there.");
                }
            }
        }, 8000);
    }

    private void openWireGuard() {
        Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(Vpn.PKG);
        if (i == null) i = getPackageManager().getLaunchIntentForPackage(Vpn.PKG);
        if (i == null) {
            toast("WireGuard app is not installed");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    /** Green when the tunnel is up, red when it is off or cannot connect, amber while it is starting. */
    private void refreshVpnState(boolean up) {
        boolean want = prefs.wantVpn();
        if (up) {
            vpnColor = Ui.GREEN;
        } else if (!want) {
            vpnColor = Ui.RED;
        } else if (prefs.tunnel().length() == 0) {
            vpnColor = Ui.AMBER;
        } else if (attempts < MAX_ATTEMPTS) {
            vpnColor = Ui.AMBER;
        } else {
            vpnColor = Ui.RED;
        }
        styleVpn();
    }

    // ---------------------------------------------------------------- tick

    private void onTick() {
        boolean up = Vpn.isUp(this);

        // auto-connect: only when a real network exists, a few tries, spaced apart
        long now = SystemClock.elapsedRealtime();
        if (up) {
            attempts = 0;
        } else if (prefs.wantVpn() && prefs.tunnel().length() > 0 && attempts < MAX_ATTEMPTS
                && (lastAttempt == 0 || now - lastAttempt >= RETRY_MS) && Vpn.hasNetwork(this)) {
            if (Vpn.send(this, prefs.tunnel(), true) == null) {
                attempts++;
                lastAttempt = now;
            } else {
                attempts = MAX_ATTEMPTS; // not installed / no permission: retrying won't help
            }
        }
        refreshVpnState(up);

        // every line is padded to the same width on the left, so the block never moves
        boolean bits = prefs.speedBits();
        meter.sample(up);
        netView.setText(rightAligned("↓" + SpeedMeter.fixed(meter.rx, bits) + " ↑" + SpeedMeter.fixed(meter.tx, bits)));
        ipView.setText(rightAligned("IP " + Stats.ip()));

        ramView.setText(rightAligned("RAM " + Stats.ram(this)));

        int day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        if (day != lastDay) {
            lastDay = day;
            showMonths(); // also redraws the circled today
        }

        loadWallpaperIfDue();
        loadFeedsIfDue();
        loadNewsIfDue();
    }

    // ---------------------------------------------------------------- misc

    /** Pads on the left to the width of the longest speed line, so the block keeps one width. */
    private static String rightAligned(String s) {
        return String.format(Locale.US, "%21s", s);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void toast(CharSequence s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
