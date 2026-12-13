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
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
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

    /** Space between the clocks, and between the clocks and the weather tiles beside them. */
    private static final int CLOCK_GAP_DP = 8;
    /** Width of the weather tiles beside the clocks. */
    private static final int TOP_WEATHER_DP = 132;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Set in onDestroy. Downloads that finish after this must not touch the views. */
    private volatile boolean destroyed;
    private final SpeedMeter meter = new SpeedMeter();
    private Prefs prefs;

    private ImageView wallpaper;
    private LinearLayout vpnBtn;
    private TextView vpnIcon;
    private TextView ramView, netView, ipView, pinHint;
    private final TextView[] weatherViews = new TextView[Places.WEATHER_SLOTS];
    private final TextView[] weatherNames = new TextView[Places.WEATHER_SLOTS];
    private final Markets.Quote[] quotes = new Markets.Quote[Markets.LABEL.length];
    private TextView marketView;
    private Ticker newsTicker, marketTicker;
    private long lastMarkets;
    private long marketsWait = FEEDS_MS;
    private int marketsPending;
    private boolean marketsFailed;
    private String placesKey = "";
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
    private final TextClock[] clockTimes = new TextClock[2];
    private final TextClock[] clockDates = new TextClock[2];
    private final TextView[] clockNames = new TextView[2];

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
        RemoteLink.start(this); // Wi-Fi listener for the Hello Remote app buttons
    }

    /** Hello Remote app buttons arrive as F9-F12 over Bluetooth (the accessibility service handles them in other apps). */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        String id = AppLink.idForKey(e.getKeyCode());
        if (id != null) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) AppLink.open(this, id);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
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
        applyPlaces();
        newsTicker.start();
        marketTicker.start();
        // a choice may have changed in Settings: fetch the new places and news now, not in 15 minutes
        String key = placesKey();
        if (!key.equals(placesKey)) {
            placesKey = key;
            lastFeeds = 0;
            lastNews = 0;
            lastMarkets = 0;
            java.util.Arrays.fill(quotes, null);
        }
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
        newsTicker.stop();
        marketTicker.stop();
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
        // the layout is drawn at its design size, then scaled to fit this screen (any TV stick or panel)
        FitLayout fit = new FitLayout(this);
        fit.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        frame.addView(fit, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // the value views must exist before the top bar and the middle row use them
        for (int i = 0; i < weatherViews.length; i++) weatherViews[i] = new TextView(this);

        root.addView(topBar(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // news: one headline box each for the world, India and the Netherlands
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(4);
        nlp.bottomMargin = dp(4);
        root.addView(newsRow(), nlp);
        root.addView(marketsRow(), nlp);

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
        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        middle.setGravity(Gravity.CENTER_VERTICAL);
        middle.addView(pinBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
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
                Ui.setBg(appsBtn, Ui.key(MainActivity.this, hasFocus));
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
                Ui.setBg(gearBtn, Ui.key(MainActivity.this, hasFocus));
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
        clocks.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < 2; i++) {
            clockTimes[i] = clockText(40, Ui.TEXT, "UTC");
            clockDates[i] = clockText(12, Ui.DIM, "UTC");
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(
                dp(TOP_WEATHER_DP), LinearLayout.LayoutParams.WRAP_CONTENT);
        wl.rightMargin = dp(CLOCK_GAP_DP);
        clocks.addView(weatherColumn(weatherTile(0), weatherTile(1)), wl);
        clocks.addView(clockBlock(0));
        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(1), dp(64));
        dlp.leftMargin = dp(CLOCK_GAP_DP);
        dlp.rightMargin = dp(CLOCK_GAP_DP);
        clocks.addView(divider, dlp);
        clocks.addView(clockBlock(1));
        LinearLayout.LayoutParams wr = new LinearLayout.LayoutParams(
                dp(TOP_WEATHER_DP), LinearLayout.LayoutParams.WRAP_CONTENT);
        wr.leftMargin = dp(CLOCK_GAP_DP);
        clocks.addView(weatherColumn(weatherTile(2), weatherTile(3)), wr);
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

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.HORIZONTAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setPadding(dp(10), dp(6), dp(10), dp(6));
        right.setBackground(flatBorder());
        right.addView(text, wrap());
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
        // the blue selection sits on the middle card whenever the calendar row has the remote's focus
        View.OnFocusChangeListener calFocus = new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                monthC.setSelected(monthL.hasFocus() || monthC.hasFocus() || monthR.hasFocus());
            }
        };
        monthL.setOnFocusChangeListener(calFocus);
        monthC.setOnFocusChangeListener(calFocus);
        monthR.setOnFocusChangeListener(calFocus);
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
        Ui.setBg(b, Ui.key(this, false));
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
        GradientDrawable border = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFF1C1C20, 0xFF0B0B0E});
        border.setCornerRadius(dp(14));
        border.setStroke(dp(1), 0xFF2C2C33);
        return border;
    }

    /** The rounded outline shared by the clocks and the network box. */
    private GradientDrawable roundBorder() {
        GradientDrawable border = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFF1C1C20, 0xFF0B0B0E});
        border.setCornerRadius(dp(24));
        border.setStroke(dp(1), 0xFF2C2C33);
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
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(name);
        value.setTextColor(Ui.TEXT);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        value.setSingleLine(true);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        value.setText("loading...");
        box.addView(value);
        return box;
    }

    /** Weather tiles stacked beside the clocks, all the same width. */
    private LinearLayout weatherColumn(View... boxes) {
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

    /** A clock box for slot 0 (left) or 1 (right) beside the calendar. */
    private LinearLayout clockBlock(int slot) {
        TextClock time = clockTimes[slot];
        TextClock date = clockDates[slot];
        LinearLayout col = clockBlockBox();
        TextView name = new TextView(this);
        name.setTextColor(Ui.DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        name.setLetterSpacing(0.15f);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setMaxWidth(dp(220));
        name.setMinWidth(dp(150));
        clockNames[slot] = name;
        col.addView(name);
        col.addView(time, wrap());
        col.addView(date);
        return col;
    }

    /** One weather tile for slot 0 to 3. Its city name is set by applyPlaces(). */
    private LinearLayout weatherTile(int slot) {
        LinearLayout box = infoBox("", weatherViews[slot]);
        // infoBox puts its label first; keep a handle on it so the city can change
        weatherNames[slot] = (TextView) box.getChildAt(0);
        return box;
    }

    /** Puts the chosen clock zones, names and weather cities on Home. Called on start and when Settings changes. */
    private void applyPlaces() {
        for (int slot = 0; slot < 2; slot++) {
            clockNames[slot].setText(prefs.clockLabel(slot));
            String zone = prefs.clockZone(slot);
            if (zone.length() > 0) {
                clockTimes[slot].setTimeZone(zone);
                clockDates[slot].setTimeZone(zone);
            }
        }
        for (int slot = 0; slot < Places.WEATHER_SLOTS; slot++) {
            weatherNames[slot].setText(prefs.weatherLabel(slot));
        }
        newsTicker.setContent(newsLine());
        marketTicker.setContent(marketsText());
    }

    private LinearLayout clockBlockBox() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(14), dp(6), dp(14), dp(6));
        col.setBackground(roundBorder());
        return col;
    }

    private void applyClockFormat() {
        String t = prefs.clock24() ? "HH:mm" : "h:mm a";
        String d = "EEE, d MMM";
        for (TextClock c : clockTimes) {
            c.setFormat12Hour(t);
            c.setFormat24Hour(t);
        }
        TextClock[] dates = clockDates;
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
    /** A clipped window across the bar; the scrolling text sits inside it. */
    private FrameLayout addWindow(LinearLayout bar, TextView text) {
        FrameLayout window = new FrameLayout(this);
        window.setClipChildren(true);
        window.addView(text, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
        bar.addView(window, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return window;
    }

    /** Prices under the news: currencies, indices and gold. Scrolls like the news. */
    private LinearLayout marketsRow() {
        marketView = new Ticker.Line(this);
        marketView.setText("loading...");
        marketView.setTextColor(Ui.TEXT);
        marketView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        marketView.setSingleLine(true);
        marketView.setHorizontallyScrolling(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(8));
        bar.setBackground(flatBorder());
        marketTicker = new Ticker(marketView, addWindow(bar, marketView), 22f); // slower, so the rates are easy to read
        return bar;
    }

    /** One full-width bar of headlines that scrolls from right to left, world, India, then the Netherlands. */
    private LinearLayout newsRow() {
        newsView = new Ticker.Line(this);
        newsView.setText("loading news...");
        newsView.setTextColor(Ui.TEXT);
        newsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        newsView.setSingleLine(true);
        newsView.setHorizontallyScrolling(true);
        newsView.setSingleLine(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(8));
        bar.setBackground(flatBorder());
        newsTicker = new Ticker(newsView, addWindow(bar, newsView), 45f);
        return bar;
    }

    /** Every choice that decides what the news bar and weather tiles show. Changes when Settings changes one. */
    private String placesKey() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2; i++) sb.append(prefs.clockLabel(i)).append(prefs.clockZone(i)).append(',');
        for (int i = 0; i < Places.WEATHER_SLOTS; i++) {
            sb.append(prefs.weatherLabel(i)).append(prefs.weatherLat(i)).append(prefs.weatherLon(i)).append(',');
        }
        for (int i = 0; i < News.NAMES.length; i++) sb.append(prefs.newsOn(i) ? '1' : '0');
        for (int i = 0; i < Markets.LABEL.length; i++) sb.append(prefs.marketOn(i) ? '1' : '0');
        return sb.toString();
    }

    /**
     * One line for the news bar: the headlines of each source that is on.
     * Example: WORLD: ...   |   INDIA: ...
     */
    private String newsLine() {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (int i = 0; i < news.length; i++) {
            if (!prefs.newsOn(i) || news[i] == null) continue;
            any = true;
            for (String h : news[i]) {
                sb.append(News.NAMES[i]).append(": ").append(h).append("   |   ");
            }
        }
        if (sb.length() == 0) {
            return anyNewsOn() ? "loading news..." : "Nothing chosen for the news bar. Pick it in Settings";
        }
        return sb.toString();
    }

    private boolean anyNewsOn() {
        for (int i = 0; i < News.NAMES.length; i++) if (prefs.newsOn(i)) return true;
        return false;
    }

    private boolean[] wantedNews() {
        boolean[] w = new boolean[News.NAMES.length];
        for (int i = 0; i < w.length; i++) w[i] = prefs.newsOn(i);
        return w;
    }

    private void loadNewsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (newsPending > 0 || (lastNews != 0 && now - lastNews < newsWait)) return;
        boolean[] wanted = wantedNews();
        int count = 0;
        for (boolean b : wanted) if (b) count++;
        lastNews = now;
        if (count == 0) {
            newsTicker.setContent(newsLine());
            return;
        }
        newsPending = count;
        newsFailed = false;
        News.fetch(new News.Listener() {
            @Override
            public void onSource(int source, String[] headlines, boolean ok) {
                if (destroyed) return;
                news[source] = headlines;
                newsTicker.setContent(newsLine());
                if (!ok) newsFailed = true;
                if (--newsPending == 0) newsWait = newsFailed ? FEED_RETRY_MS : NEWS_MS;
            }
        }, wanted);
    }

    private void loadFeedsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (feedsPending > 0 || (lastFeeds != 0 && now - lastFeeds < feedsWait)) return;
        lastFeeds = now;
        feedsFailed = false;
        double[] lat = new double[Places.WEATHER_SLOTS];
        double[] lon = new double[Places.WEATHER_SLOTS];
        for (int i = 0; i < lat.length; i++) {
            lat[i] = prefs.weatherLat(i);
            lon[i] = prefs.weatherLon(i);
        }
        feedsPending = Feeds.fetch(new Feeds.Listener() {
            @Override
            public void onWeather(int slot, String text, boolean ok) {
                if (destroyed) return;
                weatherViews[slot].setText(text);
                feedDone(ok);
            }
        }, lat, lon);
        if (feedsPending == 0) feedsWait = FEEDS_MS;
    }

    /** Every enabled market item, with its change in green when up and red when down. */
    private CharSequence marketsText() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        boolean any = false;
        for (int i = 0; i < Markets.LABEL.length; i++) {
            if (!prefs.marketOn(i)) continue;
            any = true;
            Markets.Quote q = quotes[i];
            if (sb.length() > 0) sb.append("   |   ");
            sb.append(Markets.LABEL[i]);
            if (q == null) {
                sb.append(" loading...");
            } else if (!q.ok) {
                sb.append(" unavailable");
            } else {
                sb.append(" ").append(Markets.price(i, q.price)).append(" ");
                int start = sb.length();
                String arrow = q.pct > 0.005 ? "\u25B2 " : q.pct < -0.005 ? "\u25BC " : "";
                sb.append(arrow).append(String.format(java.util.Locale.US, "%+.2f%%", q.pct));
                int color = q.pct < 0 ? Ui.RED : q.pct > 0 ? Ui.GREEN : Ui.TEXT;
                sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (!any) return "Nothing chosen for the markets bar. Pick it in Settings";
        return sb;
    }

    private void loadMarketsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (marketsPending > 0 || (lastMarkets != 0 && now - lastMarkets < marketsWait)) return;
        lastMarkets = now;
        marketsFailed = false;
        boolean[] wanted = new boolean[Markets.LABEL.length];
        for (int i = 0; i < wanted.length; i++) wanted[i] = prefs.marketOn(i);
        marketsPending = Markets.fetch(new Markets.Listener() {
            @Override
            public void onQuote(int item, Markets.Quote q) {
                if (destroyed) return;
                // a failed refresh keeps the last good price instead of showing "unavailable"
                if (q.ok || quotes[item] == null || !quotes[item].ok) quotes[item] = q;
                marketTicker.setContent(marketsText());
                if (!q.ok) marketsFailed = true;
                if (--marketsPending == 0) marketsWait = marketsFailed ? FEED_RETRY_MS : FEEDS_MS;
            }
        }, wanted);
        if (marketsPending == 0) {
            marketTicker.setContent(marketsText());
            marketsWait = FEEDS_MS;
        }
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
        Ui.setBg(vpnBtn, Ui.key(this, vpnBtn.isFocused()));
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
        loadMarketsIfDue();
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
