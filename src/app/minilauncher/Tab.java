package app.minilauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The background of everything on Home: an opaque black box with round corners that comes out of one edge of the
 * screen. The side on that edge is drawn past the bounds, so it cannot be seen. FREE is a box with all four sides.
 */
final class Tab extends Drawable {
    static final int TOP = 0, BOTTOM = 1, LEFT = 2, RIGHT = 3, FREE = 4;
    private static final int RIM = 0xFF3A3A42;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final int edge;
    private final float radius;

    Tab(Context c, int edge, float radiusDp, boolean focused) {
        this(c, edge, radiusDp, Color.BLACK, focused);
    }

    Tab(Context c, int edge, float radiusDp, int color, boolean focused) {
        this.edge = edge;
        radius = Ui.dp(c, radiusDp);
        fill.setColor(color);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Ui.dp(c, focused ? 3 : 1));
        rim.setColor(focused ? Ui.ACCENT : RIM);
    }

    @Override
    public void draw(Canvas cv) {
        float in = rim.getStrokeWidth() / 2;
        float out = radius + rim.getStrokeWidth();
        box.set(getBounds());
        box.left += edge == LEFT ? -out : in;
        box.top += edge == TOP ? -out : in;
        box.right -= edge == RIGHT ? -out : in;
        box.bottom -= edge == BOTTOM ? -out : in;
        cv.save();
        cv.clipRect(getBounds());
        cv.drawRoundRect(box, radius, radius, fill);
        cv.drawRoundRect(box, radius, radius, rim);
        cv.restore();
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
