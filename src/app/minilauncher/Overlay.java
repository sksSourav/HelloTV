package app.minilauncher;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * What the launcher shows over every other app, in small black boxes that hang from the top edge at the left: VPN (green
 * while the tunnel is up, yellow when it is not), the time of the main clock, a red mute icon while the sound is off, and
 * beside that for a moment the radio icons when the remote is used. Display only: it takes no focus and no touches, so
 * it never steals the remote from a movie. Needs "Display over other apps" (SYSTEM_ALERT_WINDOW).
 */
final class Overlay {
    private static final long POLL_MS = 2000;
    private static final long RADIOS_MS = 2500;
    /** Smaller than the boxes of Home, so that they hide little of the picture. */
    private static final int BOX_H_DP = 21, BOX_GAP_DP = 4, PAD_DP = 7, BOX_RADIUS_DP = 7;
    private static final float VPN_SP = 9.5f, TIME_SP = 12.5f;
    private static Overlay instance;

    private final Context app;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout bar;
    private final TextView vpn;
    private final TextClock time;
    private final Radios.Row radios;
    private boolean shown, radiosShown;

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
            showRadios(false);
        }
    };

    private final Radios.Listener used = new Radios.Listener() {
        @Override
        public void onUsed(int radio) {
            radios.refresh();
            showRadios(true);
            radios.blink(radio);
            handler.removeCallbacks(hideRadios);
            handler.postDelayed(hideRadios, RADIOS_MS);
        }

        @Override
        public void onMuteChanged() {
            refreshMute();
        }
    };

    private Overlay(Context c) {
        app = c.getApplicationContext();
        wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        bar = new LinearLayout(app);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBaselineAligned(false); // the letters differ in size, the boxes must not

        vpn = new TextView(app);
        vpn.setTextSize(TypedValue.COMPLEX_UNIT_SP, VPN_SP);
        vpn.setGravity(Gravity.CENTER);
        vpn.setText("VPN");
        vpn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(vpn, next(0));

        time = new TextClock(app);
        time.setTextColor(Ui.TEXT);
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, TIME_SP);
        time.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        time.setGravity(Gravity.CENTER);
        bar.addView(time, next(BOX_GAP_DP));

        radios = new Radios.Row(app);
        radios.showRadios(false);
        bar.addView(radios, next(BOX_GAP_DP));

        for (int i = 0; i < bar.getChildCount(); i++) {
            Ui.setBg(bar.getChildAt(i), new Tab(app, Tab.TOP, BOX_RADIUS_DP, false));
        }
    }

    /** Shows it while the launcher is in the background, hides it while the launcher is in front. */
    static void show(Context c, boolean on) {
        if (instance == null) instance = new Overlay(c);
        instance.setVisible(on && new Prefs(c).overlayOn());
    }

    private void setVisible(boolean on) {
        if (on && !shown && canDraw()) {
            Prefs p = new Prefs(app);
            time.setTimeZone(p.clockZone(Prefs.MAIN_CLOCK));
            time.setFormat12Hour(p.clock24() ? "HH:mm" : "h:mm a");
            time.setFormat24Hour(p.clock24() ? "HH:mm" : "h:mm a");
            // the boxes come from the top edge, but what is in them starts below the screen margin
            int top = Ui.marginY(app);
            for (int i = 0; i < bar.getChildCount(); i++) {
                View v = bar.getChildAt(i);
                int pad = dp(v == radios ? PAD_DP - 3 : PAD_DP); // the icons have 3 dp of their own
                v.setPadding(pad, top, pad, dp(2));
                v.setMinimumHeight(top + dp(BOX_H_DP));
            }
            WindowManager.LayoutParams lp = window(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = Math.max(p.vpnX(), Ui.marginX(app)); // under the VPN box of Home
            showRadios(false);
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
        vpn.setTextColor(Vpn.isUp(app) ? Ui.GREEN : Ui.AMBER);
        refreshMute();
    }

    private void showRadios(boolean on) {
        radiosShown = on;
        radios.showRadios(on);
        refreshMute();
    }

    /** The box with the icons is there while one of them is. */
    private void refreshMute() {
        radios.refreshMute();
        radios.setVisibility(radiosShown || radios.muteShown() ? View.VISIBLE : View.GONE);
    }

    private LinearLayout.LayoutParams next(int gapDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(gapDp);
        return lp;
    }

    private int dp(float v) {
        return Ui.dp(app, v);
    }
}
