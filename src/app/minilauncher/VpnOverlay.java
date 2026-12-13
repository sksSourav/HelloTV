package app.minilauncher;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * The VPN button drawn over every other app, in the same place and with the same look as the VPN button
 * on Home (top left). Green while the tunnel is up, red when it is off. While it is up it blinks. Display only: it cannot take focus or touches,
 * so it never steals the remote from a movie. Needs "Display over other apps" (SYSTEM_ALERT_WINDOW).
 */
final class VpnOverlay {
    private static final long POLL_MS = 2000;
    /** Same size as the button on Home (TOP_HEIGHT_DP in MainActivity). */
    private static final int BOX_DP = 30;
    private static final int TEXT_SP = 9;
    private static final long BLINK_MS = 600;
    private static VpnOverlay instance;

    private final Context app;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView box;
    private boolean shown;
    private boolean blinking;
    private boolean blinkDim;

    private final Runnable blink = new Runnable() {
        @Override
        public void run() {
            blinkDim = !blinkDim;
            box.setAlpha(blinkDim ? 0.2f : 1f);
            handler.postDelayed(this, BLINK_MS);
        }
    };

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, POLL_MS);
        }
    };

    private VpnOverlay(Context c) {
        app = c.getApplicationContext();
        wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        box = new TextView(app);
        box.setText("VPN");
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP);
        box.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        box.setGravity(Gravity.CENTER);
        box.setSingleLine(true);
        box.setBackground(Ui.key(app, false));
    }

    /** Shows the icon while the launcher is in the background, hides it while the launcher is in front. */
    static void show(Context c, boolean on) {
        if (instance == null) instance = new VpnOverlay(c);
        instance.setVisible(on && new Prefs(c).overlayOn());
    }

    private void setVisible(boolean on) {
        if (on && !shown && canDraw()) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    dp(BOX_DP), dp(BOX_DP),
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            Prefs p = new Prefs(app);
            // where the icon sits on Home; before Home has been drawn, the usual spot
            lp.x = p.vpnX() >= 0 ? p.vpnX() : dp(48);
            lp.y = p.vpnY() >= 0 ? p.vpnY() : dp(20);
            wm.addView(box, lp);
            shown = true;
            handler.post(poll);
        } else if (!on && shown) {
            handler.removeCallbacks(poll);
            setBlink(false);
            wm.removeView(box);
            shown = false;
        }
    }

    private boolean canDraw() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(app);
    }

    private void refresh() {
        boolean up = Vpn.isUp(app);
        box.setTextColor(up ? Ui.GREEN : Ui.RED);
        setBlink(up);
    }

    /** Blinks while the tunnel is up; steady otherwise. */
    private void setBlink(boolean on) {
        if (on && !blinking) {
            blinking = true;
            blinkDim = false;
            handler.post(blink);
        } else if (!on && blinking) {
            blinking = false;
            handler.removeCallbacks(blink);
            box.setAlpha(1f);
        }
    }

    private int dp(float v) {
        return Ui.dp(app, v);
    }
}
