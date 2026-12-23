package app.minilauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The windows of a travel box: choosing From and To, finding a stop, and the trips in full. */
final class TravelEdit {
    interface Host {
        /** Null for both: the standard route. */
        void onRoute(Trip.Stop from, Trip.Stop to);

        void onDetails();

        /** Null when this box needs no key. */
        Runnable key();
    }

    private interface Picked {
        void onStop(Trip.Stop s);
    }

    /** Search only after the typing has paused, and not for one or two letters. */
    private static final long PAUSE_MS = 900;
    private static final int LETTERS = 3;

    private TravelEdit() {}

    /** from and to are what the window shows now; nothing is kept until Save. */
    static void open(final Activity a, final TripSource source, final Trip.Stop[] standard, final Trip.Stop from,
                     final Trip.Stop to, final boolean changed, final Host host) {
        final boolean isStandard = from.same(standard[0]) && to.same(standard[1]);
        final Runnable key = isStandard ? host.key() : null;
        List<String> items = new ArrayList<String>();
        items.add("From: " + from.full());
        items.add("To: " + to.full());
        items.add("Swap from and to");
        items.add("Back to the standard route");
        items.add("Show the next trips in full");
        if (key != null) items.add("NS key for train times");
        Ui.show(new AlertDialog.Builder(a)
                .setTitle(changed ? "Travel box (not saved yet)" : "Travel box")
                .setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, items),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (which == 0 || which == 1) {
                                    final boolean first = which == 0;
                                    find(a, source, first ? "From which stop?" : "To which stop?", new Picked() {
                                        @Override
                                        public void onStop(Trip.Stop s) {
                                            open(a, source, standard, first ? s : from, first ? to : s, true, host);
                                        }
                                    });
                                } else if (which == 2) {
                                    open(a, source, standard, to, from, true, host);
                                } else if (which == 3) {
                                    open(a, source, standard, standard[0], standard[1], true, host);
                                } else if (which == 4) {
                                    host.onDetails();
                                } else {
                                    key.run();
                                }
                            }
                        })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (changed) host.onRoute(isStandard ? null : from, isStandard ? null : to);
                    }
                })
                .setNegativeButton("Cancel", null)
                .create());
    }

    /** Type a name, then pick one of the stops that are found. */
    private static void find(final Activity a, final TripSource source, String title, final Picked picked) {
        final Handler ui = new Handler(Looper.getMainLooper());
        final int pad = Ui.dp(a, 20);
        final EditText input = HomeEdit.field(a, "for example Utrecht Centraal", "", false);
        final TextView state = text(a, 13, Ui.DIM);
        final LinearLayout results = new LinearLayout(a);
        results.setOrientation(LinearLayout.VERTICAL);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, 0, pad, 0);
        box.addView(input);
        box.addView(state);
        box.addView(results);
        final ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        state.setText("Type at least " + LETTERS + " letters");
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int x, int y, int oldX, int oldY) {
                wholeOnly(scroll, results, results.getTop());
            }
        });
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                wholeOnly(scroll, results, results.getTop()); // also when the keyboard comes or goes
            }
        });
        final AlertDialog dialog = new AlertDialog.Builder(a).setTitle(title).setView(scroll)
                .setNegativeButton("Cancel", null).create();
        final int[] turn = {0}; // only the answer to the last question counts
        final String[] asked = {""};
        final Runnable ask = new Runnable() {
            @Override
            public void run() {
                String q = input.getText().toString().trim();
                if (q.length() < LETTERS || q.equals(asked[0]) || !dialog.isShowing()) return;
                asked[0] = q;
                final int mine = ++turn[0];
                state.setText("Searching...");
                source.search(q, new TripSource.Found<Trip.Stop>() {
                    @Override
                    public void onFound(List<Trip.Stop> found, String why) {
                        if (mine != turn[0] || !dialog.isShowing()) return;
                        results.removeAllViews();
                        if (found == null) asked[0] = ""; // the same name can be asked again
                        state.setText(found == null ? "Stop search: " + why
                                : found.isEmpty() ? "No stop with this name" : "Go down and press OK on the right one");
                        if (found == null) return;
                        for (final Trip.Stop s : found) {
                            TextView row = text(a, 16, Ui.TEXT);
                            row.setText(s.town.length() > 0 ? s.name + "\n" + s.town : s.name);
                            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
                            ringed(row);
                            row.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    dialog.dismiss();
                                    picked.onStop(s);
                                }
                            });
                            results.addView(row);
                        }
                    }
                });
            }
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                ui.removeCallbacks(ask);
                ui.postDelayed(ask, PAUSE_MS);
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                ui.removeCallbacks(ask);
                ask.run();
                // without the keyboard there is room for the stops
                ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(input.getWindowToken(), 0);
                return true;
            }
        });
        Ui.show(dialog);
    }

    /** Every trip with all its legs, over the whole screen. Up and Down go from trip to trip. */
    static void details(Activity a, String title, List<Trip> trips, String note, String credit) {
        final LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView head = text(a, 22, Ui.TEXT);
        head.setText(title);
        list.addView(head);
        if (trips.size() > 1) {
            TextView more = text(a, 13, Ui.DIM);
            more.setText(trips.size() + " trips. Down shows the next ones");
            more.setPadding(0, 0, 0, Ui.dp(a, 8));
            list.addView(more);
        }
        for (Trip t : trips) {
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(a, 18), Ui.dp(a, 10), Ui.dp(a, 18), Ui.dp(a, 10));
            TextView h = text(a, 18, color(t.state()));
            h.setText(t.heading());
            box.addView(h);
            for (String leg : t.details()) {
                TextView l = text(a, 15, Ui.TEXT);
                l.setText(leg);
                l.setPadding(0, Ui.dp(a, 6), 0, 0);
                box.addView(l);
            }
            ringed(box);
            list.addView(box);
        }
        TextView end = text(a, 13, Ui.DIM);
        end.setText(note.length() > 0 ? note + "\n" + credit : credit);
        end.setPadding(Ui.dp(a, 18), Ui.dp(a, 10), Ui.dp(a, 18), Ui.dp(a, 10));
        ringed(end); // so that the remote can scroll down to it
        list.addView(end);
        final ScrollView scroll = new ScrollView(a);
        scroll.addView(list);
        Ui.padScreen(scroll, 72, 28, 28);
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int x, int y, int oldX, int oldY) {
                wholeOnly(scroll, list, 0);
            }
        });
        list.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                scroll.post(new Runnable() {
                    @Override
                    public void run() {
                        wholeOnly(scroll, list, 0);
                    }
                });
            }
        });
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        d.setContentView(scroll);
        d.show();
        // Up and Down go from trip to trip; only a trip that is higher than the screen is scrolled through
        final List<View> stops = new ArrayList<View>();
        for (int i = 0; i < list.getChildCount(); i++) if (list.getChildAt(i).isFocusable()) stops.add(list.getChildAt(i));
        for (int i = 0; i < stops.size(); i++) {
            final View up = i > 0 ? stops.get(i - 1) : null, down = i + 1 < stops.size() ? stops.get(i + 1) : null;
            stops.get(i).setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int code, KeyEvent e) {
                    boolean goDown = code == KeyEvent.KEYCODE_DPAD_DOWN;
                    if (!goDown && code != KeyEvent.KEYCODE_DPAD_UP || e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    int seen = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                    if (goDown ? v.getBottom() > scroll.getScrollY() + seen : v.getTop() < scroll.getScrollY()) {
                        scroll.smoothScrollBy(0, goDown ? seen / 2 : -seen / 2);
                    } else if (goDown && down != null) {
                        down.requestFocus();
                        // ScrollView forgets its own padding when it brings something into sight
                        final int to = Math.min(down.getBottom() - seen, down.getTop());
                        scroll.post(new Runnable() {
                            @Override
                            public void run() {
                                if (to > scroll.getScrollY()) scroll.smoothScrollTo(0, to);
                            }
                        });
                    } else if (!goDown && up != null) {
                        up.requestFocus();
                        if (up == stops.get(0)) scroll.smoothScrollTo(0, 0); // the title too
                    }
                    return true;
                }
            });
        }
        stops.get(0).requestFocus();
    }

    /** Nothing is cut at the edges: what is not completely in sight is not drawn, unless it is higher than the screen. */
    private static void wholeOnly(ScrollView scroll, LinearLayout list, int offset) {
        int top = scroll.getScrollY() - offset, height = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            boolean whole = v.getTop() >= top && v.getBottom() <= top + height;
            v.setAlpha(whole || v.getHeight() > height ? 1 : 0);
        }
    }

    /** Green only when it is known to be on time. */
    static int color(int state) {
        return state == Transport.CANCELLED ? Ui.RED : state == Transport.LATE ? Ui.AMBER
                : state == Transport.ON_TIME ? Ui.GREEN : Ui.TEXT;
    }

    private static void ringed(final View v) {
        v.setFocusable(true);
        Ui.setBg(v, Ui.ring(v.getContext(), 12, Color.TRANSPARENT, false));
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean hasFocus) {
                Ui.setBg(v, Ui.ring(v.getContext(), 12, Color.TRANSPARENT, hasFocus));
            }
        });
    }

    private static TextView text(Context c, float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }
}
