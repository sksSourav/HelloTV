package app.minilauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * What the launcher shows over every other app. At the top left, hanging from the edge as on Home: the VPN box (green
 * while the tunnel is up, yellow when it is not), the two clocks, and for a moment the radio icons when the remote is
 * used. In the middle: a large mute sign while the sound is off. Display only: it takes no focus and no touches, so
 * it never steals the remote from a movie. Needs "Display over other apps" (SYSTEM_ALERT_WINDOW).
 */
final class Overlay {
    private static final long POLL_MS = 2000;
    private static final long RADIOS_MS = 2500;
    private static final int MUTE_DP = 150;
    private static Overlay instance;

    private final Context app;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout bar;
    private final TextView vpn;
    private final TextView[] names = new TextView[2];
    private final TextClock[] times = new TextClock[2];
    private final Radios.Row radios;
    private final ImageView mute;
    private boolean shown;
    private boolean muteShown;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, POLL_MS);
        }
    };

    private final Runnable hideRadios = new Runnable() {
        @Override
        public void run() {
            radios.setVisibility(View.GONE);
        }
    };

    private final Radios.Listener used = new Radios.Listener() {
        @Override
        public void onUsed(int radio) {
            radios.refresh();
            radios.setVisibility(View.VISIBLE);
            radios.blink(radio);
            handler.removeCallbacks(hideRadios);
            handler.postDelayed(hideRadios, RADIOS_MS);
        }
    };

    private Overlay(Context c) {
        app = c.getApplicationContext();
        wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        bar = new LinearLayout(app);
        bar.setOrientation(LinearLayout.HORIZONTAL);

        vpn = text(Ui.BUTTON_SP, Color.BLACK);
        vpn.setText("VPN");
        vpn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(vpn, new LinearLayout.LayoutParams(dp(Ui.BUTTON_W_DP), LinearLayout.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < 2; i++) {
            LinearLayout box = new LinearLayout(app);
            box.setGravity(Gravity.CENTER);
            box.setPadding(dp(10), 0, dp(10), 0);
            box.setBackground(new Tab(app, Tab.TOP, Ui.TAB_RADIUS_DP, false));
            names[i] = text(9, Ui.DIM);
            names[i].setSingleLine(false);
            names[i].setMaxWidth(dp(160)); // a longer name takes more lines
            box.addView(names[i]);
            times[i] = new TextClock(app);
            times[i].setTextColor(Ui.TEXT);
            times[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            times[i].setPadding(dp(7), 0, 0, 0);
            box.addView(times[i]);
            bar.addView(box, next(LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        radios = new Radios.Row(app);
        radios.setPadding(dp(9), 0, dp(9), 0);
        radios.setBackground(new Tab(app, Tab.TOP, Ui.TAB_RADIUS_DP, false));
        radios.setVisibility(View.GONE);
        bar.addView(radios, next(LinearLayout.LayoutParams.WRAP_CONTENT));

        mute = new ImageView(app);
        mute.setImageResource(R.drawable.ic_mute);
        mute.setPadding(dp(30), dp(30), dp(30), dp(30));
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(0xB0000000);
        mute.setBackground(disc);
    }

    /** Shows it while the launcher is in the background, hides it while the launcher is in front. */
    static void show(Context c, boolean on) {
        if (instance == null) instance = new Overlay(c);
        instance.setVisible(on && new Prefs(c).overlayOn());
    }

    /** Called when a mute or volume key was pressed, so the sign does not wait for the next check. */
    static void muteChanged() {
        if (instance != null && instance.shown) instance.refreshMute();
    }

    private void setVisible(boolean on) {
        if (on && !shown && canDraw()) {
            Prefs p = new Prefs(app);
            for (int i = 0; i < 2; i++) {
                names[i].setText(p.clockLabel(i));
                times[i].setTimeZone(p.clockZone(i));
                times[i].setFormat12Hour(p.clock24() ? "HH:mm" : "h:mm a");
                times[i].setFormat24Hour(p.clock24() ? "HH:mm" : "h:mm a");
            }
            // the boxes come from the top edge, but what is in them starts below the screen margin
            int top = Ui.marginY(app);
            for (int i = 0; i < bar.getChildCount(); i++) {
                View box = bar.getChildAt(i);
                box.setPadding(box.getPaddingLeft(), top, box.getPaddingRight(), 0);
                box.setMinimumHeight(top + dp(Ui.BUTTON_H_DP));
            }
            WindowManager.LayoutParams lp = window(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = Math.max(p.vpnX(), Ui.marginX(app)); // under the VPN box of Home
            radios.setVisibility(View.GONE);
            wm.addView(bar, lp);
            shown = true;
            Radios.listen(used);
            handler.post(poll);
        } else if (!on && shown) {
            handler.removeCallbacks(poll);
            handler.removeCallbacks(hideRadios);
            Radios.forget(used);
            wm.removeView(bar);
            shown = false;
            refreshMute();
        }
    }

    private WindowManager.LayoutParams window(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
    }

    private boolean canDraw() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(app);
    }

    private void refresh() {
        Ui.setBg(vpn, new Tab(app, Tab.TOP, Ui.TAB_RADIUS_DP, Vpn.isUp(app) ? Ui.GREEN : Ui.AMBER, false));
        refreshMute();
    }

    private void refreshMute() {
        boolean want = shown && Mute.isMuted(app);
        if (want && !muteShown) {
            WindowManager.LayoutParams lp = window(dp(MUTE_DP), dp(MUTE_DP));
            lp.gravity = Gravity.CENTER;
            wm.addView(mute, lp);
        } else if (!want && muteShown) {
            wm.removeView(mute);
        }
        muteShown = want;
    }

    private TextView text(float sp, int color) {
        TextView t = new TextView(app);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        return t;
    }

    private LinearLayout.LayoutParams next(int width) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(Ui.BUTTON_GAP_DP);
        return lp;
    }

    private int dp(float v) {
        return Ui.dp(app, v);
    }
}
