package app.minilauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** The small windows on Home in which the user picks a place or types something. */
final class HomeEdit {
    interface Typed {
        void onText(String text);
    }

    private HomeEdit() {}

    /** A list of places for a clock or a weather box, with typing one as the first item. */
    static void pick(final Activity a, final boolean clock, final int slot, final Runnable changed) {
        final Prefs prefs = new Prefs(a);
        final String[] presets = clock ? Places.CLOCK_LABEL : Places.WEATHER_LABEL;
        String[] items = new String[presets.length + 1];
        items[0] = "Type a country or city";
        System.arraycopy(presets, 0, items, 1, presets.length);
        Ui.show(new AlertDialog.Builder(a)
                .setTitle(clock ? "Which time?" : "Weather where?")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            find(a, prefs, clock, slot, changed);
                            return;
                        }
                        if (clock) prefs.setClockPlace(slot, which - 1);
                        else prefs.setWeatherPlace(slot, which - 1);
                        changed.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .create());
    }

    /** Types a country or city. Open-Meteo finds it; the clock uses its time zone. */
    private static void find(final Activity a, final Prefs prefs, final boolean clock, final int slot,
                             final Runnable changed) {
        type(a, clock ? "Country or city for the clock" : "Country or city for the weather",
                "for example Germany or Mumbai", "", false, new Typed() {
                    @Override
                    public void onText(final String query) {
                        if (query.length() == 0) return;
                        Geo.find(query, new Geo.Callback() {
                            @Override
                            public void onFound(String name, double lat, double lon, String zone) {
                                if (a.isFinishing()) return;
                                if (clock && zone.length() == 0) {
                                    say(a, "No time zone for " + query + ". Try a country name");
                                    return;
                                }
                                if (clock) prefs.setClockTyped(slot, name.toUpperCase(Locale.ROOT), zone);
                                else prefs.setWeatherTyped(slot, name.toUpperCase(Locale.ROOT), lat, lon);
                                changed.run();
                            }

                            @Override
                            public void onNotFound() {
                                if (!a.isFinishing()) say(a, "Not found: " + query + ". Try another name");
                            }
                        });
                    }
                });
    }

    /** One line to type in. secret keeps the keyboard from learning or suggesting words. */
    static void type(Activity a, String title, String hint, String now, boolean secret, final Typed done) {
        final EditText input = field(a, hint, now, secret);
        android.widget.FrameLayout padded = new android.widget.FrameLayout(a);
        padded.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);
        padded.addView(input);
        final AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(padded)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        done.onText(input.getText().toString().trim());
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                return true;
            }
        });
        Ui.show(dialog);
    }

    /** Where the user types. A long text goes on in the next line. */
    static EditText field(Activity a, String hint, String now, boolean secret) {
        EditText input = new EditText(a);
        input.setTextColor(Ui.TEXT);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | (secret ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        input.setHorizontallyScrolling(false); // a long text goes on in the next line; Enter still saves
        input.setMaxLines(Integer.MAX_VALUE);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setHint(hint);
        input.setText(now);
        input.setSelection(input.length());
        return input;
    }

    private static void say(Activity a, String s) {
        Toast.makeText(a, s, Toast.LENGTH_LONG).show();
    }
}
