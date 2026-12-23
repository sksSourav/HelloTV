package app.minilauncher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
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

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Home screen.
 * Hanging from the top edge: VPN switch, Apps, Settings and the radio icons, the two clocks with the weather beside
 * them, and network, IP and RAM. Below: news and markets. Middle: pinned apps, with a travel box at each side edge.
 * Rising from the bottom edge: three months, the current month in the centre.
 * OK on a clock, a weather box, the news, the markets or a travel box changes what it shows.
 * The 1-second tick (clocks excepted) only runs while this screen is visible.
 */
public class MainActivity extends Activity {
    private static final long TICK_MS = 1000;
    private static final long RETRY_MS = 20000;
    private static final int MAX_ATTEMPTS = 5;
    private static final long WALLPAPER_MS = 15 * 60 * 1000;
    private static final float WALLPAPER_ALPHA = 0.18f;
    /** Without the screen margin under it: as much as fits, but not less than CALENDAR_MIN_DP. */
    private static final int CALENDAR_DP = 205, CALENDAR_MIN_DP = 170;
    /** Width of the travel boxes at the side edges, beside the pinned apps. */
    private static final int TRAVEL_DP = 166;
    private static final long TRAVEL_MS = 60 * 1000;
    /** Without news from the bus or train service for this long, the last times are no longer shown. */
    private static final long TRAVEL_OLD_MS = 5 * 60 * 1000;
    private static final long OWN_MS = 5 * 60 * 1000, OWN_OLD_MS = 12 * 60 * 1000;
    /** From and To of each box until the user chooses others. */
    private static final Trip.Stop BUSSTATION = new Trip.Stop("Amstelveen Busstation", "Amstelveen, NL", "nl-OpenOV_NL:S:57240010", 52.30202, 4.858123);
    private static final Trip.Stop[][] STANDARD = {
            {BUSSTATION, new Trip.Stop("Utrecht Centraal", "Utrecht, NL", "de-DELFI_000008400621", 52.0894, 5.1101)},
            {BUSSTATION, new Trip.Stop("Amsterdam Bijlmer ArenA", "Amsterdam, NL", "", 52.311428, 4.947374)},
    };
    private static final long FEEDS_MS = 15 * 60 * 1000;
    private static final long NEWS_MS = 30 * 60 * 1000;
    /** When a side-box or news download failed, try again after this long. */
    private static final long FEED_RETRY_MS = 20 * 1000;

    /** Space between the clocks, and between the clocks and the weather boxes beside them. */
    private static final int CLOCK_GAP_DP = 6;
    /** Width of the weather boxes beside the clocks, when there is room; see fitTop(). */
    private static final int TOP_WEATHER_DP = 126, TOP_WEATHER_MIN_DP = 70;
    private static final int MAIN_CLOCK_MIN_DP = 108, CLOCK_MIN_DP = 80;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Set in onDestroy. Downloads that finish after this must not touch the views. */
    private volatile boolean destroyed;
    private final SpeedMeter meter = new SpeedMeter();
    private Prefs prefs;
    /** The screen margin that Home was built with, in percent and in pixels of the design size. */
    private int margin, marginX, marginY;
    private LinearLayout topLeft, topRight;
    private final LinearLayout[] clockBlocks = new LinearLayout[2], weatherColumns = new LinearLayout[2];

    private ImageView wallpaper;
    private LinearLayout vpnBtn;
    private TextView vpnIcon;
    private TextView ramView, netView, ipView, pinHint;
    private final TextView[] weatherViews = new TextView[Places.WEATHER_SLOTS];
    private final TextView[] weatherNames = new TextView[Places.WEATHER_SLOTS];
    private final Map<String, Markets.Quote> quotes = new HashMap<String, Markets.Quote>();
    private Pager newsBar, marketBar;
    private long lastMarkets;
    private long marketsWait = FEEDS_MS;
    /** Doubles after every refusal: the quote service refuses for longer when it is asked too often. */
    private long marketsRetry = FEED_RETRY_MS;
    private int marketsPending;
    private boolean marketsFailed;
    private final List<String> marketsRefused = new ArrayList<String>();
    private String weatherKey = "", newsKey = "", marketKey = ""; // the choices the last downloads were for
    private long lastFeeds;
    private long feedsWait = FEEDS_MS;
    private int feedsPending; // downloads still running for the side boxes
    private boolean feedsFailed;
    private long lastNews;
    private long newsWait = NEWS_MS;
    private int newsPending; // news downloads still running
    private boolean newsFailed;
    private final Map<String, String[]> news = new HashMap<String, String[]>();
    private Radios.Row radios;
    private final TextView[][] travelRows = new TextView[2][Transport.ROWS * 2]; // Utrecht, Bijlmer; two lines each
    private final LinearLayout[] travelBoxes = new LinearLayout[2];
    private LinearLayout middle;
    private final TextView[] travelNotes = new TextView[2];
    private List<Transport.Ride> buses, trains;
    private long busesAt, trainsAt, lastTravel;
    /** The boxes for which the user chose a route. One at a time and seldom: the planner is run by volunteers. */
    private TripSource planner;
    private final List<List<Trip>> own = new ArrayList<List<Trip>>(java.util.Arrays.asList((List<Trip>) null, null));
    private final long[] ownAt = new long[2], ownAsked = new long[2];
    private final int[] ownTurn = new int[2]; // goes up with every other route, so a late answer for the old one is dropped
    private final String[] ownWhy = {"loading...", "loading..."};
    private final TextView[] travelTitles = new TextView[2];
    private boolean badKey;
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
    private int ticks;
    private int calCenter; // months from now shown in the centre card

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            onTick();
            handler.postDelayed(this, TICK_MS);
        }
    };

    private final Radios.Listener radioUsed = new Radios.Listener() {
        @Override
        public void onUsed(int radio) {
            radios.blink(radio);
        }

        @Override
        public void onMuteChanged() {
            showMute();
        }
    };

    /** A choice was changed on Home: show it and download what it needs now, not at the next refresh. */
    private final Runnable choiceChanged = new Runnable() {
        @Override
        public void run() {
            applyPlaces();
            refreshChoices();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        planner = new Transitous(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        setContentView(build());
        appsBtn.requestFocus();
        RemoteLink.start(this); // Wi-Fi listener for the Hello Remote app buttons
    }

    /** Hello Remote's special keys, when the accessibility service has not taken them already. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        return RemoteInput.onKey(this, e) || super.dispatchKeyEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Overlay.show(this, false);
        if (prefs.margin() != margin) {
            recreate(); // it was changed in Settings
            return;
        }
        Radios.listen(radioUsed);
        radios.refresh(); // the width that this may change is dealt with in applyPlaces()
        // Remember where the VPN box is drawn, so the one over other apps appears in the same place.
        vpnBtn.post(new Runnable() {
            @Override
            public void run() {
                int[] xy = new int[2];
                vpnBtn.getLocationOnScreen(xy);
                prefs.setVpnX(xy[0]);
            }
        });
        applyClockFormat();
        applyPlaces();
        newsBar.start();
        marketBar.start();
        refreshChoices();
        refreshPins();
        showMonths();
        if (prefs.wallpaperOn()) {
            loadWallpaperIfDue();
        } else {
            wallpaper.setImageDrawable(null);
        }
        lastTravel = 0;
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
        newsBar.stop();
        marketBar.stop();
        Radios.forget(radioUsed);
        Overlay.show(this, true);
        super.onPause();
    }

    /** A Home launcher has nowhere to go back to. */
    @Override
    public void onBackPressed() {
    }

    // ---------------------------------------------------------------- UI

    private View build() {
        margin = prefs.margin();
        marginX = dp(FitLayout.DESIGN_W_DP) * margin / 100;
        marginY = dp(FitLayout.DESIGN_H_DP) * margin / 100;
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);

        wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaper.setAlpha(WALLPAPER_ALPHA);
        frame.addView(wallpaper, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // the layout is drawn at its design size, then scaled to fit this screen (any TV stick or panel)
        FitLayout fit = new FitLayout(this);
        fit.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        frame.addView(fit, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.addView(topBar(), acrossLp(LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams nlp = acrossLp(LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(6);
        root.addView(newsRow(), nlp);
        LinearLayout.LayoutParams mlp = acrossLp(LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(4);
        root.addView(marketsRow(), mlp);

        // middle: pinned apps take the space that is left between the travel boxes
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
        middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        middle.setGravity(Gravity.CENTER_VERTICAL);
        middle.setPadding(marginX, 0, marginX, 0);
        travelBoxes[0] = travelBox(0);
        travelBoxes[1] = travelBox(1);
        middle.addView(travelBoxes[0], new LinearLayout.LayoutParams(dp(TRAVEL_DP), LinearLayout.LayoutParams.WRAP_CONTENT));
        middle.addView(pinBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        middle.addView(travelBoxes[1], new LinearLayout.LayoutParams(dp(TRAVEL_DP), LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(middle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(calendarRow(), acrossLp(Math.max(dp(CALENDAR_DP), marginY + dp(CALENDAR_MIN_DP))));

        styleVpn();
        return frame;
    }

    /** Full width, except for a margin at both sides. */
    private LinearLayout.LayoutParams acrossLp(int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height);
        lp.leftMargin = marginX;
        lp.rightMargin = marginX;
        return lp;
    }

    /**
     * Everything here hangs from the top edge, with what is in it below the screen margin. Left: VPN, Apps, Settings,
     * radio icons. Right: network, IP, RAM. Middle: the clocks and the weather, which take the width that is left.
     */
    private LinearLayout topBar() {
        LinearLayout top = new LinearLayout(this);
        top.setBaselineAligned(false);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.HORIZONTAL);

        vpnIcon = new TextView(this); // the word VPN; its colour shows the state
        vpnIcon.setText("VPN");
        vpnIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, Ui.BUTTON_SP);
        vpnIcon.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        vpnIcon.setGravity(Gravity.CENTER);
        vpnIcon.setSingleLine(true);
        vpnBtn = hangingButton(vpnIcon, Ui.BUTTON_W_DP);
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
        left.addView(vpnBtn, buttonLp(0));

        appsBtn = hangingButton(new Icons.Glyph(this), 13);
        appsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppsActivity.class));
            }
        });
        left.addView(appsBtn, buttonLp(Ui.BUTTON_GAP_DP));

        gearBtn = hangingButton(new Icons.Gear(this), 14);
        gearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        left.addView(gearBtn, buttonLp(Ui.BUTTON_GAP_DP));

        radios = new Radios.Row(this);
        radios.setPadding(dp(6), marginY, dp(6), 0);
        Ui.setBg(radios, new Tab(this, Tab.TOP, Ui.TAB_RADIUS_DP, false));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, marginY + dp(Ui.BUTTON_H_DP));
        rlp.leftMargin = dp(Ui.BUTTON_GAP_DP);
        left.addView(radios, rlp);
        topLeft = left;
        top.addView(left, wrap());
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout clocks = new SameHeight(this);
        for (int i = 0; i < 2; i++) {
            clockTimes[i] = clockText(38, i == Prefs.MAIN_CLOCK ? Ui.TEXT : Ui.DIM, "UTC"); // sizes: applyClockFormat()
            clockDates[i] = clockText(12, Ui.DIM, "UTC");
        }
        weatherColumns[0] = weatherColumn(0, 1);
        weatherColumns[1] = weatherColumn(2, 3);
        clocks.addView(weatherColumns[0], new LinearLayout.LayoutParams(
                dp(TOP_WEATHER_DP), LinearLayout.LayoutParams.MATCH_PARENT));
        for (int i = 0; i < 2; i++) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT);
            clp.leftMargin = dp(CLOCK_GAP_DP);
            clockBlocks[i] = clockBlock(i);
            clocks.addView(clockBlocks[i], clp);
        }
        LinearLayout.LayoutParams wr = new LinearLayout.LayoutParams(
                dp(TOP_WEATHER_DP), LinearLayout.LayoutParams.MATCH_PARENT);
        wr.leftMargin = dp(CLOCK_GAP_DP);
        clocks.addView(weatherColumns[1], wr);
        top.addView(clocks, wrap());
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.END);
        text.setPadding(dp(10), marginY + dp(2), dp(10), dp(7));
        Ui.setBg(text, new Tab(this, Tab.TOP, Ui.TAB_RADIUS_DP, false));
        netView = statText(Ui.TEXT);
        ramView = statText(Ui.DIM);
        ipView = statText(Ui.DIM);
        text.addView(netView, wrap());
        text.addView(ipView, wrap());
        text.addView(ramView, wrap());
        topRight = text;
        top.addView(text, wrap());
        return top;
    }

    /** The red mute icon makes the box of the radio icons wider, so the weather gets less room. */
    private void showMute() {
        if (radios.refreshMute()) fitTop();
    }

    /** Gives the weather the width that the others leave. When that is little, its texts take more lines. */
    private void fitTop() {
        int room = dp(FitLayout.DESIGN_W_DP) - 2 * marginX - 3 * dp(CLOCK_GAP_DP) - 2 * dp(Ui.BUTTON_GAP_DP);
        for (View v : new View[] {topLeft, topRight, clockBlocks[0], clockBlocks[1]}) {
            v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            room -= v.getMeasuredWidth();
        }
        for (LinearLayout col : weatherColumns) {
            col.getLayoutParams().width = Math.max(dp(TOP_WEATHER_MIN_DP), Math.min(dp(TOP_WEATHER_DP), room / 2));
            col.requestLayout();
        }
    }

    /** Lets the remote select a box and shows a blue rim while it is selected. */
    private void selectable(final View v, final int edge, final Runnable onOk) {
        v.setFocusable(true);
        v.setClickable(true);
        Ui.setBg(v, new Tab(this, edge, Ui.TAB_RADIUS_DP, false));
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean hasFocus) {
                Ui.setBg(v, new Tab(MainActivity.this, edge, Ui.TAB_RADIUS_DP, hasFocus));
            }
        });
        if (onOk == null) return;
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                onOk.run();
            }
        });
    }

    /** Three month cards. Click the left card to go back a month, the right card to go forward. */
    private LinearLayout calendarRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        monthL = new MonthView(this);
        monthC = new MonthView(this);
        monthR = new MonthView(this);
        for (MonthView m : new MonthView[] {monthL, monthC, monthR}) m.setPadding(0, 0, 0, marginY);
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

    /** A black box that hangs from the top edge, holding one icon. */
    private LinearLayout hangingButton(View icon, int iconDp) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, marginY, 0, 0);
        b.addView(icon, new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));
        selectable(b, Tab.TOP, null);
        return b;
    }

    private LinearLayout.LayoutParams buttonLp(int leftMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(Ui.BUTTON_W_DP), marginY + dp(Ui.BUTTON_H_DP));
        lp.leftMargin = dp(leftMarginDp);
        return lp;
    }

    private TextView statText(int color) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        t.setTypeface(Typeface.MONOSPACE);
        t.setGravity(Gravity.END);
        t.setText(rightAligned("-"));
        return t;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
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

    /** One clock, slot 0 (left) or 1 (right). */
    private LinearLayout clockBlock(final int slot) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(10), marginY + dp(2), dp(10), dp(6));
        TextView name = new TextView(this);
        name.setTextColor(Ui.DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        name.setLetterSpacing(0.1f);
        name.setGravity(Gravity.CENTER);
        int width = dp(slot == Prefs.MAIN_CLOCK ? MAIN_CLOCK_MIN_DP : CLOCK_MIN_DP);
        name.setMaxWidth(width); // a longer name takes more lines
        name.setMinWidth(width);
        col.setMinimumHeight(marginY + dp(80)); // the weather beside it needs this much, also with the smaller 12-hour time
        clockNames[slot] = name;
        col.addView(name);
        col.addView(clockTimes[slot], wrap());
        col.addView(clockDates[slot]);
        selectable(col, Tab.TOP, new Runnable() {
            @Override
            public void run() {
                HomeEdit.pick(MainActivity.this, true, slot, choiceChanged);
            }
        });
        return col;
    }

    /** Two cities in one box beside the clocks. Each can be selected and changed on its own. */
    private LinearLayout weatherColumn(int upper, int lower) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        Ui.setBg(col, new Tab(this, Tab.TOP, Ui.TAB_RADIUS_DP, false));
        col.setPadding(0, marginY, 0, 0);
        col.addView(weatherCell(upper), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        View line = new View(this);
        line.setBackgroundColor(0xFF2C2C33);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        llp.leftMargin = dp(10);
        llp.rightMargin = dp(10);
        col.addView(line, llp);
        col.addView(weatherCell(lower), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return col;
    }

    /** One city, slot 0 to 3. */
    private LinearLayout weatherCell(final int slot) {
        final LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.setPadding(dp(10), 0, dp(3), 0);
        TextView name = line(10, Ui.DIM);
        name.setLetterSpacing(0.02f);
        weatherNames[slot] = name;
        cell.addView(name);
        weatherViews[slot] = line(12.5f, Ui.TEXT);
        weatherViews[slot].setText("loading...");
        cell.addView(weatherViews[slot]);
        cell.setFocusable(true);
        cell.setClickable(true);
        cell.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                Ui.setBg(cell, hasFocus ? Ui.ring(MainActivity.this, Ui.TAB_RADIUS_DP, Color.TRANSPARENT, true) : null);
            }
        });
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HomeEdit.pick(MainActivity.this, false, slot, choiceChanged);
            }
        });
        return cell;
    }

    /** Text that goes on in a next line when it does not fit. */
    private TextView line(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return t;
    }

    // ---------------------------------------------------------------- travel

    /** Next departures, at the side of the screen. 0: to Utrecht, left. 1: to Bijlmer, right. */
    private LinearLayout travelBox(final int which) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(9), dp(5), dp(7), dp(6));
        travelTitles[which] = line(10, Ui.DIM);
        box.addView(travelTitles[which]);
        showRoute(which);
        for (int i = 0; i < Transport.ROWS * 2; i++) {
            TextView t = line(i % 2 == 0 ? 13 : 12, i % 2 == 0 ? Ui.TEXT : Ui.DIM);
            t.setIncludeFontPadding(false);
            t.setPadding(0, dp(i % 2 == 0 ? 4 : 1), 0, 0);
            t.setVisibility(View.GONE);
            travelRows[which][i] = t;
            box.addView(t);
        }
        travelNotes[which] = line(12, Ui.TEXT);
        travelNotes[which].setPadding(0, dp(3), 0, 0);
        travelNotes[which].setText("loading...");
        box.addView(travelNotes[which]);
        selectable(box, Tab.FREE, new Runnable() {
            @Override
            public void run() {
                editTravel(which);
            }
        });
        return box;
    }

    private boolean ownRoute(int which) {
        return prefs.travelStop(which, true) != null && prefs.travelStop(which, false) != null;
    }

    /** Whether the planner gives the times. To Bijlmer the bus service is fresher; to Utrecht it is NS, if there is a key. */
    private boolean planned(int which) {
        return ownRoute(which) || which == 0 && prefs.nsKey().length() == 0;
    }

    private Trip.Stop stop(int which, boolean from) {
        return ownRoute(which) ? prefs.travelStop(which, from) : STANDARD[which][from ? 0 : 1];
    }

    private void showRoute(int which) {
        travelTitles[which].setText(stop(which, true).name + " \u2192 " + stop(which, false).name);
    }

    private void editTravel(final int which) {
        TravelEdit.open(this, planner, STANDARD[which], stop(which, true), stop(which, false), false, new TravelEdit.Host() {
            @Override
            public void onRoute(Trip.Stop from, Trip.Stop to) {
                prefs.setTravel(which, from, to);
                ownTurn[which]++;
                own.set(which, null);
                ownAsked[which] = 0;
                ownWhy[which] = "loading...";
                lastTravel = 0;
                showRoute(which);
                showTravel();
            }

            @Override
            public void onDetails() {
                boolean mine = planned(which) && (ownRoute(which) || ownTrips(which) != null);
                long now = System.currentTimeMillis();
                List<Trip> trips = mine ? ownTrips(which) : freshBuses() == null ? null
                        : Transport.trips(freshBuses(), which == 0 ? freshTrains() : null, now);
                String note = trips == null ? "Times: " + (mine ? ownWhy[which] : "no live times now")
                        : trips.isEmpty() ? "No trips found"
                        : !mine && which == 0 && freshTrains() == null ? "Buses only. " + trainNote() : "";
                TravelEdit.details(MainActivity.this, stop(which, true).full() + " \u2192 " + stop(which, false).full(),
                        trips == null ? new ArrayList<Trip>() : mine ? Trip.upcoming(trips, now) : trips, note,
                        mine ? planner.credit() : "Bus times from OVapi" + (which == 0 ? ", train times from NS" : ""));
            }

            @Override
            public Runnable key() {
                return which != 0 || prefs.nsKey().length() == 0 ? null : new Runnable() {
                    @Override
                    public void run() {
                        typeNsKey();
                    }
                };
            }
        });
    }

    /** What the planner said last, unless that is too long ago. */
    private List<Trip> ownTrips(int which) {
        return SystemClock.elapsedRealtime() - ownAt[which] < OWN_OLD_MS ? own.get(which) : null;
    }

    private List<Transport.Ride> freshBuses() {
        return buses != null && SystemClock.elapsedRealtime() - busesAt < TRAVEL_OLD_MS ? buses : null;
    }

    private List<Transport.Ride> freshTrains() {
        return trains != null && SystemClock.elapsedRealtime() - trainsAt < TRAVEL_OLD_MS ? trains : null;
    }

    private String trainNote() {
        return badKey ? "NS refused the key: press OK" : "No train times now";
    }

    /** Asks for the route that the user chose, at most every five minutes, also when it failed. */
    private void loadOwnIfDue(final int which) {
        long now = SystemClock.elapsedRealtime();
        if (ownAsked[which] != 0 && now - ownAsked[which] < OWN_MS) return;
        ownAsked[which] = now;
        final int turn = ownTurn[which];
        planner.trips(stop(which, true), stop(which, false), new TripSource.Found<Trip>() {
            @Override
            public void onFound(List<Trip> found, String why) {
                if (destroyed || turn != ownTurn[which]) return;
                ownWhy[which] = why;
                if (found != null) {
                    own.set(which, found);
                    ownAt[which] = SystemClock.elapsedRealtime();
                }
                showTravel();
            }
        });
    }

    private void typeNsKey() {
        HomeEdit.type(this, "NS key for train times",
                prefs.nsKey().length() > 0 ? "A key is saved. Type a new one to replace it" : "Free from apiportal.ns.nl",
                "", true, new HomeEdit.Typed() {
                    @Override
                    public void onText(String key) {
                        if (key.length() == 0) return;
                        prefs.setNsKey(key);
                        badKey = false;
                        lastTravel = 0;
                    }
                });
    }

    private void loadTravelIfDue() {
        for (int i = 0; i < 2; i++) if (planned(i)) loadOwnIfDue(i);
        if (ownRoute(0) && ownRoute(1)) return;
        long now = SystemClock.elapsedRealtime();
        if (lastTravel != 0 && now - lastTravel < TRAVEL_MS) return;
        lastTravel = now;
        TransportFeed.fetch(ownRoute(0) ? "" : prefs.nsKey(), new TransportFeed.Listener() {
            @Override
            public void onBuses(List<Transport.Ride> found) {
                if (destroyed) return;
                if (found != null) {
                    buses = found;
                    busesAt = SystemClock.elapsedRealtime();
                } else if (busesAt == 0) {
                    busesAt = 1; // asked, and nothing came
                }
                showTravel();
            }

            @Override
            public void onTrains(List<Transport.Ride> found, boolean refused) {
                if (destroyed) return;
                badKey = refused;
                if (found != null) {
                    trains = found;
                    trainsAt = SystemClock.elapsedRealtime();
                }
                showTravel();
            }
        });
    }

    /** Redraws both boxes from the last downloads, so buses that have left disappear. */
    private void showTravel() {
        long clock = System.currentTimeMillis();
        for (int i = 0; i < 2; i++) {
            // while the planner has no answer for the standard route, the buses are shown
            if (ownRoute(i) || planned(i) && ownTrips(i) != null) {
                List<Trip> t = ownTrips(i);
                List<Transport.Row> rows = t == null ? null : Trip.rows(t, clock);
                showRows(i, rows, t == null ? ownWhy[i] : rows.isEmpty() ? "no trips found" : null);
            } else if (busesAt == 0) {
                showRows(i, null, "loading...");
            } else {
                List<Transport.Ride> b = freshBuses(), t = freshTrains();
                List<Transport.Row> rows = b == null ? null : i == 0 ? Transport.busAndTrain(b, t, clock) : Transport.bus(b, clock);
                showRows(i, rows, b == null ? "no live times now" : rows.isEmpty() ? "no buses soon"
                        : i == 0 && t == null ? trainNote() : null);
            }
        }
    }

    /** note: an extra line under the rows, or null. */
    private void showRows(int which, List<Transport.Row> rows, String note) {
        travelNotes[which].setVisibility(note != null ? View.VISIBLE : View.GONE);
        travelNotes[which].setText(note);
        for (int i = 0; i < Transport.ROWS; i++) {
            TextView a = travelRows[which][i * 2], d = travelRows[which][i * 2 + 1];
            boolean used = rows != null && i < rows.size();
            a.setVisibility(used ? View.VISIBLE : View.GONE);
            d.setVisibility(used ? View.VISIBLE : View.GONE);
            if (!used) continue;
            Transport.Row r = rows.get(i);
            int color = TravelEdit.color(r.state);
            SpannableStringBuilder s = new SpannableStringBuilder(r.time + "  " + r.line);
            s.setSpan(new ForegroundColorSpan(color), 0, r.time.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (r.state == Transport.CANCELLED) {
                s.setSpan(new android.text.style.StrikethroughSpan(), 0, s.length(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            a.setText(s);
            d.setText(r.detail);
            d.setTextColor(r.state == Transport.CANCELLED ? Ui.RED : Ui.DIM);
        }
        // If long texts make the box too high, the last departures go; the others stay complete.
        for (int i = Transport.ROWS - 1; i > 0 && middle.getHeight() > 0; i--) {
            travelBoxes[which].measure(View.MeasureSpec.makeMeasureSpec(dp(TRAVEL_DP), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (travelBoxes[which].getMeasuredHeight() <= middle.getHeight()) break;
            travelRows[which][i * 2].setVisibility(View.GONE);
            travelRows[which][i * 2 + 1].setVisibility(View.GONE);
        }
    }

    // ---------------------------------------------------------------- choices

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
        for (MonthView m : new MonthView[] {monthL, monthC, monthR}) if (m != null) m.setZone(mainZone());
        for (int slot = 0; slot < Places.WEATHER_SLOTS; slot++) {
            weatherNames[slot].setText(prefs.weatherLabel(slot));
        }
        newsBar.setItems(newsItems());
        marketBar.setItems(marketItems());
        fitTop();
    }

    /** The day of the calendar is that of the main clock. */
    private java.util.TimeZone mainZone() {
        String zone = prefs.clockZone(Prefs.MAIN_CLOCK);
        return zone.length() > 0 ? java.util.TimeZone.getTimeZone(zone) : java.util.TimeZone.getDefault();
    }

    private void applyClockFormat() {
        String t = prefs.clock24() ? "HH:mm" : "h:mm a";
        String d = "EEE, d MMM";
        for (int i = 0; i < 2; i++) {
            boolean main = i == Prefs.MAIN_CLOCK;
            clockTimes[i].setFormat12Hour(t);
            clockTimes[i].setFormat24Hour(t);
            clockTimes[i].setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    prefs.clock24() ? main ? 46 : 28 : main ? 30 : 19); // "12:45 PM" is wider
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
        List<ComponentName> pins = Pins.list(this);
        for (ComponentName cn : pins) {
            pinRow.addView(pinTile(cn, pins.size()), wrap());
        }
        pinHint.setVisibility(pinRow.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private View pinTile(final ComponentName cn, int count) {
        boolean small = count > 4;
        int pad = dp(small ? 5 : 10);
        int room = dp(FitLayout.DESIGN_W_DP) - 2 * marginX - 2 * dp(TRAVEL_DP) - dp(8);
        int width = Math.min(dp(small ? 90 : 116), room / count - 2 * pad); // a long name takes more lines
        PackageManager pm = getPackageManager();
        final LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(pad, dp(8), pad, dp(8));
        t.setFocusable(true);
        t.setClickable(true);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(Pins.icon(pm, cn));
        t.addView(icon, new LinearLayout.LayoutParams(dp(small ? 48 : 56), dp(small ? 48 : 56)));

        TextView name = new TextView(this);
        name.setText(Pins.label(pm, cn));
        name.setTextColor(Ui.TEXT);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, small ? 12 : 13);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT);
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

    /** Prices under the news: currencies, indices and gold. As many as fit, then the next ones. */
    private LinearLayout marketsRow() {
        marketBar = new Pager(this);
        marketBar.setText("loading...");

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(4), dp(14), dp(4));
        selectable(bar, Tab.FREE, new Runnable() {
            @Override
            public void run() {
                HomeEdit.type(MainActivity.this, "Markets, with commas between them",
                        "for example EUR = INR, NIFTY 50, Apple", prefs.marketItems(), false, new HomeEdit.Typed() {
                            @Override
                            public void onText(String items) {
                                prefs.setMarketItems(items);
                                choiceChanged.run();
                            }
                        });
            }
        });
        bar.addView(marketBar, fullWidth());
        return bar;
    }

    /** One full-width bar that shows the headlines one after the other. */
    private LinearLayout newsRow() {
        newsBar = new Pager(this);
        newsBar.setText("loading news...");

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(4), dp(14), dp(4));
        selectable(bar, Tab.FREE, new Runnable() {
            @Override
            public void run() {
                HomeEdit.type(MainActivity.this, "News topics, with commas between them",
                        "for example World, India, Formula 1", prefs.newsTopics(), false, new HomeEdit.Typed() {
                            @Override
                            public void onText(String topics) {
                                prefs.setNewsTopics(topics);
                                choiceChanged.run();
                            }
                        });
            }
        });
        bar.addView(newsBar, fullWidth());
        return bar;
    }

    /** Downloads again whatever the changed choices need. */
    private void refreshChoices() {
        StringBuilder weather = new StringBuilder();
        for (int i = 0; i < Places.WEATHER_SLOTS; i++) {
            weather.append(prefs.weatherLat(i)).append(' ').append(prefs.weatherLon(i)).append(' ');
        }
        if (!weather.toString().equals(weatherKey)) {
            weatherKey = weather.toString();
            lastFeeds = 0;
        }
        if (!prefs.newsTopics().equals(newsKey)) {
            newsKey = prefs.newsTopics();
            lastNews = 0;
        }
        if (!prefs.marketItems().equals(marketKey)) {
            marketKey = prefs.marketItems();
            marketsRefused.clear();
            lastMarkets = 0;
        }
    }

    /** For the news bar: the headlines of each topic, for example "WORLD: ...". */
    private List<String> newsItems() {
        List<String> out = new ArrayList<String>();
        List<String> topics = Items.split(prefs.newsTopics());
        for (String topic : topics) {
            if (news.get(topic) == null) continue;
            for (String h : news.get(topic)) out.add(topic.toUpperCase(Locale.ROOT) + ": " + h);
        }
        if (out.isEmpty()) out.add(topics.isEmpty() ? "No news topics. Press OK here to type some" : "loading news...");
        return out;
    }

    private void loadNewsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (newsPending > 0 || (lastNews != 0 && now - lastNews < newsWait)) return;
        List<String> topics = Items.split(prefs.newsTopics());
        lastNews = now;
        news.keySet().retainAll(topics);
        newsPending = topics.size();
        newsFailed = false;
        News.fetch(new News.Listener() {
            @Override
            public void onTopic(String topic, String[] headlines, boolean ok) {
                if (destroyed) return;
                // a failed refresh keeps the last headlines
                if (ok || news.get(topic) == null) news.put(topic, headlines);
                newsBar.setItems(newsItems());
                if (!ok) newsFailed = true;
                if (--newsPending == 0) newsWait = newsFailed ? FEED_RETRY_MS : NEWS_MS;
            }
        }, topics);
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

    /** Every market item, with its change in green when up and red when down. */
    private List<CharSequence> marketItems() {
        List<String> items = Items.split(prefs.marketItems());
        List<CharSequence> out = new ArrayList<CharSequence>();
        if (items.isEmpty()) out.add("No markets. Press OK here to type some");
        for (String item : items) {
            Markets.Quote q = quotes.get(item);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(q == null ? item.toUpperCase(Locale.ROOT) : q.label).append(' ');
            if (q == null) {
                sb.append("loading...");
            } else if (q.state != Markets.Quote.OK) {
                sb.append(q.state == Markets.Quote.UNKNOWN ? "not found" : "unavailable");
            } else {
                sb.append(q.price).append(' ');
                int start = sb.length();
                String arrow = q.pct > 0.005 ? "\u25B2 " : q.pct < -0.005 ? "\u25BC " : "";
                sb.append(arrow).append(String.format(Locale.US, "%+.2f%%", q.pct));
                int color = q.pct < 0 ? Ui.RED : q.pct > 0 ? Ui.GREEN : Ui.TEXT;
                sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            out.add(sb);
        }
        return out;
    }

    private void loadMarketsIfDue() {
        long now = SystemClock.elapsedRealtime();
        if (marketsPending > 0 || (lastMarkets != 0 && now - lastMarkets < marketsWait)) return;
        lastMarkets = now;
        marketsFailed = false;
        List<String> items = Items.split(prefs.marketItems());
        quotes.keySet().retainAll(items);
        // after a refusal, ask only for what was refused: asking for all again brings the next refusal
        if (!marketsRefused.isEmpty()) items.retainAll(marketsRefused);
        if (items.isEmpty()) items = Items.split(prefs.marketItems());
        marketsRefused.clear();
        marketsPending = items.size();
        if (items.isEmpty()) return;
        Markets.fetch(new Markets.Listener() {
            @Override
            public void onQuote(String item, Markets.Quote q) {
                if (destroyed) return;
                boolean failed = q.state == Markets.Quote.FAILED;
                // a failed refresh keeps the last good price instead of showing "unavailable"
                if (!failed || quotes.get(item) == null) quotes.put(item, q);
                marketBar.setItems(marketItems());
                if (failed) {
                    marketsFailed = true;
                    marketsRefused.add(item);
                }
                if (--marketsPending == 0) {
                    marketsWait = marketsFailed ? marketsRetry : FEEDS_MS;
                    marketsRetry = marketsFailed ? Math.min(marketsRetry * 2, FEEDS_MS) : FEED_RETRY_MS;
                }
            }
        }, items);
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
        showMute();

        // every line is padded to the same width on the left, so the block never moves
        boolean bits = prefs.speedBits();
        meter.sample(up);
        netView.setText(rightAligned("↓" + SpeedMeter.fixed(meter.rx, bits) + " ↑" + SpeedMeter.fixed(meter.tx, bits)));
        ipView.setText(rightAligned("IP " + Stats.ip()));

        ramView.setText(rightAligned("RAM " + Stats.ram(this)));

        int day = Calendar.getInstance(mainZone()).get(Calendar.DAY_OF_MONTH);
        if (day != lastDay) {
            lastDay = day;
            showMonths(); // also redraws the circled today
        }

        loadWallpaperIfDue();
        loadFeedsIfDue();
        loadNewsIfDue();
        loadMarketsIfDue();
        loadTravelIfDue();
        if (++ticks % 10 == 0) {
            showTravel();
            radios.refresh();
        }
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
