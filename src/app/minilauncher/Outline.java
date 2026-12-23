package app.minilauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.widget.ImageView;
import android.widget.TextClock;
import android.widget.TextView;

/** Letters and icons with a thin dark edge. They have no box, so this keeps them readable on any picture. */
final class Outline {
    private static final float EDGE_DP = 1.5f;
    /** A shadow is soft at its edge; a few on top of each other are a clear line. */
    private static final int SHADOWS = 5;

    private Outline() {}

    private static void shadow(TextView t) {
        t.setShadowLayer(Ui.dp(t.getContext(), EDGE_DP), 0, 0, Color.BLACK);
    }

    static final class Text extends TextView {
        Text(Context c) {
            super(c);
            shadow(this);
        }

        @Override
        protected void onDraw(Canvas c) {
            for (int i = 0; i < SHADOWS; i++) super.onDraw(c);
        }
    }

    static final class Clock extends TextClock {
        Clock(Context c) {
            super(c);
            shadow(this);
        }

        @Override
        protected void onDraw(Canvas c) {
            for (int i = 0; i < SHADOWS; i++) super.onDraw(c);
        }
    }

    /** Needs a padding of at least the width of the edge. */
    static final class Icon extends ImageView {
        private final Paint black = new Paint();

        Icon(Context c) {
            super(c);
            black.setColorFilter(new PorterDuffColorFilter(0xE6000000, PorterDuff.Mode.SRC_IN));
        }

        @Override
        protected void onDraw(Canvas c) {
            float edge = Math.max(Ui.dp(getContext(), 1), getWidth() / 75f); // thicker for a large icon
            c.saveLayer(0, 0, getWidth(), getHeight(), black);
            for (int i = 0; i < 8; i++) {
                c.save();
                c.translate((float) (edge * Math.cos(i * Math.PI / 4)), (float) (edge * Math.sin(i * Math.PI / 4)));
                super.onDraw(c);
                c.restore();
            }
            c.restore();
            super.onDraw(c);
        }
    }
}
