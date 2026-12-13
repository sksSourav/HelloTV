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
    /** Hello Remote's blue: marks the focused item. */
    static final int ACCENT = 0xFF3D8BFF;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /**
     * A round dark key with a thin rim, as on Hello Remote. The focused key gets a blue rim.
     */
    static GradientDrawable key(Context c, boolean focused) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFF1C1C20, 0xFF0B0B0E});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 999));
        g.setStroke(dp(c, focused ? 3 : 2), focused ? ACCENT : 0xFF2C2C33);
        return g;
    }

    /** Rounded outline; when focused it gets a blue ring and a faint blue fill. */
    static GradientDrawable ring(Context c, float radiusDp, int idleStroke, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(focused ? 0x333D8BFF : Color.TRANSPARENT);
        g.setStroke(dp(c, focused ? 3 : 2), focused ? ACCENT : idleStroke);
        return g;
    }

    /** The border of the clocks and the calendar: a thin rounded outline, blue when focused. */
    static GradientDrawable box(Context c, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 10));
        g.setColor(focused ? 0x333D8BFF : Color.TRANSPARENT);
        g.setStroke(dp(c, focused ? 3 : 1), focused ? ACCENT : 0x55FFFFFF);
        return g;
    }

    static void setBg(View v, GradientDrawable g) {
        v.setBackground(g);
    }
}
