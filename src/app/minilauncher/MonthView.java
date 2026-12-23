package app.minilauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * One month in a black box that rises from the bottom edge of the screen. The offset is in months from this month (0 = now).
 * Today is circled when this card shows the current month.
 */
final class MonthView extends View {
    private static final int WEEK_ROWS = 6;
    private static final int BORDER_DIM = 0xFF3A3A42;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); // black
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float density;
    private int offset;
    private boolean centre;

    MonthView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(Ui.TEXT);
        border.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gainFocus, direction, previous);
        invalidate();
    }

    /** Shows the month {@code monthOffset} months from now. {@code highlight} marks the centre card. */
    void setMonth(int monthOffset, boolean highlight) {
        offset = monthOffset;
        centre = highlight;
        invalidate();
    }

    private java.util.TimeZone zone = java.util.TimeZone.getDefault();

    /** Where it has to be a new day for today to move on. */
    void setZone(java.util.TimeZone z) {
        zone = z;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth();
        float h = getHeight();
        // the blue selection outline shows when the remote's focus is on this card
        boolean selected = centre && isSelected(); // only the middle card is ever selected
        float stroke = (selected ? 3 : centre ? 2 : 1) * density;
        border.setStrokeWidth(stroke);
        border.setColor(selected ? Ui.ACCENT : centre ? Ui.DIM : BORDER_DIM);
        float radius = 16 * density;
        // the bottom side is drawn below the view, so it cannot be seen
        box.set(stroke / 2, stroke / 2, w - stroke / 2, h + radius + stroke);
        cv.drawRoundRect(box, radius, radius, fill);
        cv.drawRoundRect(box, radius, radius, border);

        Calendar today = Calendar.getInstance(zone);
        Calendar shown = (Calendar) today.clone();
        shown.add(Calendar.MONTH, offset);
        shown.set(Calendar.DAY_OF_MONTH, 1);
        int lead = (shown.get(Calendar.DAY_OF_WEEK) - shown.getFirstDayOfWeek() + 7) % 7;
        int days = shown.getActualMaximum(Calendar.DAY_OF_MONTH);
        int todayNum = today.get(Calendar.DAY_OF_MONTH);

        float pad = 11 * density;
        float titleH = 30 * density;
        float headH = 18 * density;
        float gridTop = pad + titleH + headH;
        float cellW = (w - 2 * pad) / 7f;
        float cellH = (h - gridTop - Math.max(pad, getPaddingBottom())) / WEEK_ROWS; // the padding is the screen margin

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Ui.TEXT);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(15 * density);
        cv.drawText(new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(shown.getTime()),
                w / 2, pad + titleH * 0.7f, paint);

        paint.setTextSize(10 * density);
        paint.setTypeface(Typeface.DEFAULT);
        Calendar wd = Calendar.getInstance();
        wd.set(Calendar.DAY_OF_WEEK, shown.getFirstDayOfWeek());
        SimpleDateFormat fmt = new SimpleDateFormat("EEE", Locale.getDefault());
        for (int col = 0; col < 7; col++) {
            paint.setColor(weekend(shown.getFirstDayOfWeek(), col) ? Ui.RED : Ui.TEXT);
            cv.drawText(fmt.format(wd.getTime()), pad + (col + 0.5f) * cellW, pad + titleH + headH * 0.7f, paint);
            wd.add(Calendar.DAY_OF_MONTH, 1);
        }

        paint.setTextSize(13 * density);
        for (int d = 1; d <= days; d++) {
            int idx = lead + d - 1;
            float cx = pad + (idx % 7 + 0.5f) * cellW;
            float cy = gridTop + (idx / 7 + 0.5f) * cellH;
            boolean isToday = offset == 0 && d == todayNum;
            if (isToday) {
                ring.setStrokeWidth(1.5f * density);
                cv.drawCircle(cx, cy, Math.min(cellW, cellH) * 0.5f, ring);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            } else {
                paint.setTypeface(Typeface.DEFAULT);
            }
            paint.setColor(weekend(shown.getFirstDayOfWeek(), idx % 7) ? Ui.RED : Ui.TEXT);
            cv.drawText(String.valueOf(d), cx, cy - (paint.descent() + paint.ascent()) / 2, paint);
        }
    }

    /** True for the Saturday and Sunday columns. col 0 is the first day of the week. */
    private static boolean weekend(int firstDay, int col) {
        int dow = (firstDay - Calendar.SUNDAY + col) % 7 + Calendar.SUNDAY;
        return dow == Calendar.SUNDAY || dow == Calendar.SATURDAY;
    }
}
