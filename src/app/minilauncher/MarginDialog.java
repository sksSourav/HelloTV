package app.minilauncher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.TextView;

/** Sets the screen margin: Left and Right move a thin frame, until the whole frame can be seen on this TV. */
final class MarginDialog extends Dialog {
    private final Prefs prefs;
    private final Runnable saved;
    private final Frame frame;
    private int percent;

    MarginDialog(Activity a, Runnable saved) {
        super(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        this.saved = saved;
        prefs = new Prefs(a);
        percent = prefs.margin();
        frame = new Frame(a);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        setContentView(frame);
        show(percent);
    }

    private void show(int p) {
        percent = Math.max(0, Math.min(Prefs.MARGIN_MAX, p));
        frame.setText("Screen margin " + percent + "%\n\nLeft or Right: until you see all four sides of the blue frame,"
                + " close to the edges of the TV\nOK: save\nBack: leave it as it was");
        frame.invalidate();
    }

    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) {
            show(percent - 1);
        } else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            show(percent + 1);
        } else if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            if (e.getRepeatCount() > 0) return true;
            prefs.setMargin(percent);
            dismiss();
            saved.run();
        } else {
            return super.onKeyDown(key, e);
        }
        return true;
    }

    private final class Frame extends TextView {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

        Frame(Context c) {
            super(c);
            setGravity(Gravity.CENTER);
            setTextColor(Ui.TEXT);
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            int side = Ui.dp(c, 120);
            setPadding(side, 0, side, 0);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Ui.dp(c, 2));
            line.setColor(Ui.ACCENT);
        }

        @Override
        protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            float x = getWidth() * percent / 100f, y = getHeight() * percent / 100f, half = line.getStrokeWidth() / 2;
            cv.drawRect(x + half, y + half, getWidth() - x - half, getHeight() - y - half, line);
        }
    }
}
