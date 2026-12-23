package app.minilauncher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Plain grid of every launchable app, sorted by name. Back returns Home. */
public class AppsActivity extends Activity {
    private static final class Entry {
        String label;
        Drawable icon;
        Intent intent;
    }

    private final List<Entry> items = new ArrayList<Entry>();
    private GridView grid;
    private BaseAdapter adapter;
    private int lines = 1, linesFor; // see lines()

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(Ui.dp(this, 48), Ui.dp(this, 36), Ui.dp(this, 48), Ui.dp(this, 24));

        grid = new GridView(this);
        grid.setNumColumns(6);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Ui.dp(this, 16));
        grid.setHorizontalSpacing(Ui.dp(this, 8));
        grid.setSelector(Ui.ring(this, 16, Color.TRANSPARENT, true));
        grid.setVerticalScrollBarEnabled(false);
        grid.setClipToPadding(false);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                launch(items.get(pos));
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                Toast.makeText(AppsActivity.this,
                        Pins.toggle(AppsActivity.this, items.get(pos).intent.getComponent()),
                        Toast.LENGTH_SHORT).show();
                return true;
            }
        });
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return items.size();
            }

            @Override
            public Object getItem(int i) {
                return items.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                Holder h;
                if (v == null) {
                    h = new Holder(AppsActivity.this);
                    v = h.row;
                    v.setTag(h);
                } else {
                    h = (Holder) v.getTag();
                }
                Entry e = items.get(i);
                h.icon.setImageDrawable(e.icon);
                h.label.setText(e.label);
                h.label.setMinLines(lines(h.label));
                return v;
            }
        };
        grid.setAdapter(adapter);
        root.addView(grid, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        grid.requestFocus();

        final Context app = getApplicationContext();
        Net.POOL.execute(new Runnable() {
            @Override
            public void run() {
                final List<Entry> found = load(app);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return; // closed while the list was loading
                        items.clear();
                        items.addAll(found);
                        linesFor = 0;
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        });
    }

    /** Lines that the longest name needs. All tiles take as many, because a grid wants rows of one height. */
    private int lines(TextView label) {
        int room = grid.getColumnWidth() - Ui.dp(this, 12);
        if (room <= 0) return 1;
        if (room != linesFor) {
            linesFor = room;
            lines = 1;
            for (Entry e : items) {
                lines = Math.max(lines, new android.text.StaticLayout(e.label, label.getPaint(), room,
                        android.text.Layout.Alignment.ALIGN_NORMAL, 1, 0, true).getLineCount());
            }
        }
        return lines;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Overlay.show(this, false);
    }

    @Override
    protected void onPause() {
        Overlay.show(this, true);
        super.onPause();
    }

    private static final class Holder {
        final LinearLayout row;
        final ImageView icon;
        final TextView label;

        Holder(Context c) {
            row = new LinearLayout(c);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            row.setPadding(Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 10));
            icon = new ImageView(c);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(c, 68), Ui.dp(c, 68)));
            label = new TextView(c);
            label.setTextColor(Ui.TEXT);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 8);
            row.addView(label, lp);
        }
    }

    private static List<Entry> load(Context c) {
        PackageManager pm = c.getPackageManager();
        List<Entry> out = new ArrayList<Entry>();
        Set<String> seen = new HashSet<String>();
        seen.add(c.getPackageName());

        String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : cats) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (!seen.add(pkg)) continue;
                Entry e = new Entry();
                CharSequence l = ri.loadLabel(pm);
                e.label = l == null ? pkg : l.toString();
                try {
                    e.icon = ri.loadIcon(pm);
                } catch (Exception ex) {
                    Log.w(Vpn.TAG, "icon failed for " + pkg);
                }
                e.intent = new Intent(Intent.ACTION_MAIN)
                        .addCategory(cat)
                        .setComponent(new ComponentName(pkg, ri.activityInfo.name))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                out.add(e);
            }
        }
        Collections.sort(out, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void launch(Entry e) {
        try {
            startActivity(e.intent);
        } catch (Exception ex) {
            Toast.makeText(this, "Can't open " + e.label, Toast.LENGTH_SHORT).show();
        }
    }
}
