package app.minilauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** Small view helpers shared by both screens. */
final class Ui {
    static final int TEXT = 0xFFF3F4F6;
    static final int DIM = 0xFF9CA3AF;
    static final int GREEN = 0xFF4ADE80;
    static final int AMBER = 0xFFFBBF24;
    static final int RED = 0xFFF87171;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Rounded outline; when focused it gets a white ring and a light fill. */
    static GradientDrawable ring(Context c, float radiusDp, int idleStroke, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(focused ? 0x33FFFFFF : Color.TRANSPARENT);
        g.setStroke(dp(c, focused ? 3 : 2), focused ? Color.WHITE : idleStroke);
        return g;
    }

    /** The border of the clocks and the calendar: a thin rounded outline, white when focused. */
    static GradientDrawable box(Context c, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 10));
        g.setColor(focused ? 0x33FFFFFF : Color.TRANSPARENT);
        g.setStroke(dp(c, focused ? 3 : 1), focused ? Color.WHITE : 0x55FFFFFF);
        return g;
    }

    static void setBg(View v, GradientDrawable g) {
        v.setBackground(g);
    }
}
