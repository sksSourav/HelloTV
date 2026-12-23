package app.minilauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** Small view helpers shared by both screens. */
final class Ui {
    static final int TEXT = 0xFFF3F4F6;
    static final int DIM = 0xFF9CA3AF;
    static final int GREEN = 0xFF4ADE80;
    static final int AMBER = 0xFFFBBF24;
    static final int RED = 0xFFF87171;
    /** Hello Remote's blue: marks the focused item. */
    static final int ACCENT = 0xFF3D8BFF;

    /** The boxes that hang from the top edge, the same on Home and over other apps. */
    static final int BUTTON_W_DP = 36, BUTTON_H_DP = 32, BUTTON_GAP_DP = 5, TAB_RADIUS_DP = 10;
    static final float BUTTON_SP = 10;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** The screen margin at the left and right side, in pixels of this screen. */
    static int marginX(Context c) {
        return c.getResources().getDisplayMetrics().widthPixels * new Prefs(c).margin() / 100;
    }

    /** The same at the top and bottom. */
    static int marginY(Context c) {
        return c.getResources().getDisplayMetrics().heightPixels * new Prefs(c).margin() / 100;
    }

    /** Padding for a whole screen: at least this much, and never less than the screen margin. */
    static void padScreen(View v, int xDp, int topDp, int bottomDp) {
        Context c = v.getContext();
        int x = Math.max(dp(c, xDp), marginX(c)), y = marginY(c);
        v.setPadding(x, Math.max(dp(c, topDp), y), x, Math.max(dp(c, bottomDp), y));
    }

    /** Shows a dialog that stays inside the screen margin, however much is in it. */
    static void show(android.app.AlertDialog d) {
        GradientDrawable box = new GradientDrawable();
        box.setColor(0xFF37474F);
        box.setCornerRadius(dp(d.getContext(), 6));
        int x = dp(d.getContext(), 16), y = Math.max(x, marginY(d.getContext()));
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(box, x, y, x, y));
        d.show();
    }

    /** Rounded outline; when focused it gets a blue ring and a faint blue fill. */
    static GradientDrawable ring(Context c, float radiusDp, int idleStroke, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(focused ? 0x333D8BFF : Color.TRANSPARENT);
        g.setStroke(dp(c, focused ? 3 : 2), focused ? ACCENT : idleStroke);
        return g;
    }

    static void setBg(View v, Drawable g) {
        v.setBackground(g);
    }
}
