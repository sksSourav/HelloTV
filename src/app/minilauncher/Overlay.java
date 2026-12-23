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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * What the launcher shows over every other app, without any box behind it. At the top left: VPN (green while the tunnel
 * is up, yellow when it is not), the time of the main clock, and for a moment the radio icons when the remote is used.
 * In the middle: a large mute sign while the sound is off. Display only: it takes no focus and no touches, so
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
    private final TextClock time;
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

        vpn = new Outline.Text(app);
        vpn.setTextSize(TypedValue.COMPLEX_UNIT_SP, Ui.BUTTON_SP + 2);
        vpn.setGravity(Gravity.CENTER);
        vpn.setText("VPN");
        vpn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(vpn, next(0));

        time = new Outline.Clock(app);
        time.setTextColor(Ui.TEXT);
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        time.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        time.setGravity(Gravity.CENTER);
        bar.addView(time, next(Ui.BUTTON_GAP_DP));

        radios = new Radios.Row(app, true);
        radios.setVisibility(View.GONE);
        bar.addView(radios, next(Ui.BUTTON_GAP_DP));

        mute = new Outline.Icon(app);
        mute.setImageResource(R.drawable.ic_mute);
        mute.setPadding(dp(30), dp(30), dp(30), dp(30));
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
            time.setTimeZone(p.clockZone(Prefs.MAIN_CLOCK));
            time.setFormat12Hour(p.clock24() ? "HH:mm" : "h:mm a");
            time.setFormat24Hour(p.clock24() ? "HH:mm" : "h:mm a");
            // everything starts below the screen margin
            int top = Ui.marginY(app);
            for (int i = 0; i < bar.getChildCount(); i++) {
                View v = bar.getChildAt(i);
                v.setPadding(dp(2), top, dp(2), 0);
                v.setMinimumHeight(top + dp(Ui.BUTTON_H_DP));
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
        vpn.setTextColor(Vpn.isUp(app) ? Ui.GREEN : Ui.AMBER);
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
