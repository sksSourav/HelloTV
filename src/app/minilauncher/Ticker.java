package app.minilauncher;

import android.content.Context;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.View;
import android.view.View.MeasureSpec;
import android.widget.TextView;

/**
 * Moves a one-line text from right to left, smoothly, one step per screen frame, in an endless loop.
 * The text is written twice, with a gap between the copies, so when the first copy has left the
 * window the second copy is exactly where the first one was: there is no blank stretch in the loop.
 * New content can be set at any time; the position is kept, so a refresh does not restart the scroll.
 */
final class Ticker {
    private static final String GAP = "      |      ";

    private final TextView text;
    private final View window;
    private final float density;
    private final float speedDpPerS;
    private float period; // width of one copy of the content, gap included
    private float x;
    private boolean started;
    private boolean running;
    private long last;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long nanos) {
            if (!running) return;
            int w = window.getWidth();
            if (w > 0 && !started) {
                x = w; // the text starts just outside the right edge
                started = true;
            }
            if (last != 0 && started) {
                x -= speedDpPerS * density * (nanos - last) / 1e9f;
            }
            last = nanos;
            if (started && period > 0) {
                while (x <= -period) x += period; // one copy has gone: continue with the next
            }
            text.setTranslationX(x);
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    /** speedDpPerS: how fast the text moves, in dp per second. */
    Ticker(TextView text, View window, float speedDpPerS) {
        this.text = text;
        this.window = window;
        this.density = text.getResources().getDisplayMetrics().density;
        this.speedDpPerS = speedDpPerS;
    }

    /** Sets the content, written twice in a loop. */
    void setContent(CharSequence content) {
        CharSequence one = TextUtils.concat(content, GAP);
        period = text.getPaint().measureText(one, 0, one.length());
        text.setText(TextUtils.concat(one, one));
    }

    /** A one-line text that is always as wide as its text, so the loop is never cut at the window edge. */
    static final class Line extends TextView {
        Line(Context c) {
            super(c);
            setSingleLine(true);
            setEllipsize(null);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
        }
    }

    void start() {
        if (running) return;
        running = true;
        last = 0;
        Choreographer.getInstance().postFrameCallback(frame);
    }

    void stop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(frame);
    }
}
