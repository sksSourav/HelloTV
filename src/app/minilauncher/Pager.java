package app.minilauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The text of the news and markets bars. It never cuts an item: it shows as many whole items as fit next to each other,
 * and after some seconds the next ones. When an item is wider than the bar the letters get a little smaller, and if
 * that is not enough it goes on in a second line.
 */
final class Pager extends TextView {
    private static final float[] SIZES_SP = {14, 13, 12};
    private static final String GAP = "   |   ";
    private static final int FADE_MS = 250;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<CharSequence> items = Collections.emptyList();
    private final List<CharSequence> pages = new ArrayList<CharSequence>();
    private int page;
    private boolean running;
    private boolean waiting; // for the next page

    private final Runnable next = new Runnable() {
        @Override
        public void run() {
            waiting = false;
            if (pages.size() < 2) return;
            page = (page + 1) % pages.size();
            animate().alpha(0).setDuration(FADE_MS).withEndAction(new Runnable() {
                @Override
                public void run() {
                    show();
                    animate().alpha(1).setDuration(FADE_MS);
                }
            });
            schedule();
        }
    };

    Pager(Context c) {
        super(c);
        setTextColor(Ui.TEXT);
        setGravity(Gravity.CENTER_VERTICAL);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, SIZES_SP[0]);
    }

    /** New content can come at any time; the bar stays at about the same page. */
    void setItems(List<? extends CharSequence> now) {
        items = new ArrayList<CharSequence>(now);
        layOut();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w == oldW) return;
        post(new Runnable() { // the text cannot change during a layout
            @Override
            public void run() {
                layOut();
            }
        });
    }

    private void layOut() {
        int room = getWidth() - getPaddingLeft() - getPaddingRight() - 2;
        if (room <= 0 || items.isEmpty()) return;
        float[] widths = new float[items.size()];
        int lines = 1;
        for (float sp : SIZES_SP) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            lines = 1;
            for (int i = 0; i < widths.length; i++) {
                widths[i] = Layout.getDesiredWidth(items.get(i), getPaint());
                if (widths[i] > room) lines = Math.max(lines, new StaticLayout(items.get(i), getPaint(), room,
                        Layout.Alignment.ALIGN_NORMAL, 1, 0, true).getLineCount());
            }
            if (lines == 1) break;
        }
        setMinLines(lines); // for all pages, so that the rest of Home does not move
        pages.clear();
        for (int[] p : Pages.pack(widths, Layout.getDesiredWidth(GAP, getPaint()), room)) {
            CharSequence s = items.get(p[0]);
            for (int i = p[0] + 1; i < p[1]; i++) s = TextUtils.concat(s, GAP, items.get(i));
            pages.add(s);
        }
        if (page >= pages.size()) page = 0;
        show();
        if (!waiting) schedule();
    }

    private void show() {
        if (page < pages.size()) setText(pages.get(page));
    }

    private void schedule() {
        handler.removeCallbacks(next);
        waiting = running && pages.size() > 1;
        if (waiting) handler.postDelayed(next, Pages.millis(pages.get(page).length()));
    }

    void start() {
        running = true;
        schedule();
    }

    void stop() {
        running = false;
        waiting = false;
        handler.removeCallbacks(next);
    }
}
