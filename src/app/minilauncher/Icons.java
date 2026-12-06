package app.minilauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small drawn icons, so the launcher needs no image assets. */
final class Icons {
    private Icons() {}

    /** Draws a 3x3 grid of rounded squares (the Apps icon). */
    static final class Glyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Glyph(Context c) {
            super(c);
            p.setColor(Ui.TEXT);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float size = Math.min(getWidth(), getHeight());
            float cell = size / 3.7f;
            float gap = cell * 0.35f;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    float x = col * (cell + gap);
                    float y = row * (cell + gap);
                    r.set(x, y, x + cell, y + cell);
                    cv.drawRoundRect(r, cell * 0.25f, cell * 0.25f, p);
                }
            }
        }
    }

    /** A cog: eight teeth round a disc, with a hole in the middle (the Settings icon). */
    static final class Gear extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Gear(Context c) {
            super(c);
            p.setColor(Ui.TEXT);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float R = Math.min(getWidth(), getHeight()) / 2f;
            cv.drawCircle(cx, cy, R * 0.66f, p);
            for (int i = 0; i < 8; i++) {
                cv.save();
                cv.rotate(i * 45, cx, cy);
                r.set(cx - R * 0.2f, cy - R, cx + R * 0.2f, cy - R * 0.5f);
                cv.drawRoundRect(r, R * 0.06f, R * 0.06f, p);
                cv.restore();
            }
            p.setColor(Color.BLACK);
            cv.drawCircle(cx, cy, R * 0.28f, p);
            p.setColor(Ui.TEXT);
        }
    }
}
