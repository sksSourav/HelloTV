package app.minilauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Launcher settings, opened from the gear on Home. Back returns Home. */
public class SettingsActivity extends Activity {
    private static final String WG_PERM = "com.wireguard.android.permission.CONTROL_TUNNELS";

    private Prefs prefs;
    private LinearLayout screen;
    private LinearLayout list;
    private View firstRow;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.padScreen(root, 72, 28, 28);
        screen = root;

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setPadding(0, 0, 0, Ui.dp(this, 8));
        root.addView(title);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    @Override
    protected void onPause() {
        Overlay.show(this, true);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Overlay.show(this, false);
        rebuild(); // permissions and the default launcher can change while this screen is open
    }

    /** Redraws every row from the current state, so a change shows at once. */
    private void rebuild() {
        // rows are made again, so remember which one had focus and give it back afterwards
        String keep = null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View c = list.getChildAt(i);
            if (c.hasFocus() && c.getTag() != null) keep = (String) c.getTag();
        }
        list.removeAllViews();
        firstRow = null;

        section("Launcher");
        addRow("Clocks, weather, news, markets and travel", "Change these on Home: go to a box and press OK", "", null);
        boolean home = isDefaultHome();
        addRow("Default launcher", home
                        ? "Hello TV is the Home screen. Press OK to stop other launchers in the background"
                        : "Opens the Default home app page. Pick Hello TV",
                home ? "YES" : "NO", new Runnable() {
                    @Override
                    public void run() {
                        if (isDefaultHome()) {
                            stopOtherLaunchers();
                        } else {
                            openDefaultHome();
                        }
                    }
                });
        addRow("24-hour clock", "Clock on Home uses 24-hour time", prefs.clock24() ? "ON" : "OFF", new Runnable() {
            @Override
            public void run() {
                prefs.setClock24(!prefs.clock24());
                rebuild();
            }
        });
        addRow("Background photo", "A faint photo behind Home, changed every 15 minutes",
                prefs.wallpaperOn() ? "ON" : "OFF", new Runnable() {
                    @Override
                    public void run() {
                        prefs.setWallpaperOn(!prefs.wallpaperOn());
                        rebuild();
                    }
                });
        addRow("Screen margin", "Space at the edges, for a TV that cuts off a part of the picture",
                prefs.margin() + "%", new Runnable() {
                    @Override
                    public void run() {
                        new MarginDialog(SettingsActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                Ui.padScreen(screen, 72, 28, 28);
                                rebuild();
                            }
                        }).show();
                    }
                });
        boolean overlay = overlayGranted();
        addRow("Show over other apps", overlay
                        ? "VPN, the time of the left clock, a red icon while the sound is off, and the radio icons when the remote is used"
                        : "Needs permission to display over other apps. Press OK to allow it",
                !overlay ? "SETUP" : prefs.overlayOn() ? "ON" : "OFF", new Runnable() {
                    @Override
                    public void run() {
                        if (!overlayGranted()) {
                            openOverlayPermission();
                            return;
                        }
                        prefs.setOverlayOn(!prefs.overlayOn());
                        rebuild();
                    }
                });
        addRow("Clear pinned apps", "Remove every app from the middle of Home",
                "", new Runnable() {
                    @Override
                    public void run() {
                        prefs.setPinned(new ArrayList<String>());
                        Toast.makeText(SettingsActivity.this, "Pinned apps cleared", Toast.LENGTH_SHORT).show();
                        rebuild();
                    }
                });

        section("VPN");
        String tunnel = prefs.tunnel();
        addRow("WireGuard tunnel", tunnel.length() == 0 ? "Not set yet" : "The tunnel the VPN switch controls",
                tunnel.length() == 0 ? "-" : tunnel, null);
        addRow("Open WireGuard", "This WireGuard version ignores remote on/off commands, so switch the tunnel in WireGuard",
                "", new Runnable() {
                    @Override
                    public void run() {
                        openWireGuard();
                    }
                });

        section("Permissions");
        boolean wg = granted(WG_PERM);
        addRow("Control WireGuard", "Lets this launcher switch the WireGuard tunnel",
                wg ? "YES" : "NO", new Runnable() {
                    @Override
                    public void run() {
                        openAppDetails();
                    }
                });
        section("System settings");
        addRow("Android settings", "The TV's main Settings menu", "", new Runnable() {
            @Override
            public void run() {
                openSystem(Settings.ACTION_SETTINGS);
            }
        });
        addRow("Accessibility", "Accessibility settings for the TV",
                "", new Runnable() {
                    @Override
                    public void run() {
                        openSystem(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                    }
                });
        addRow("Sound", "Volume and audio output", "", new Runnable() {
            @Override
            public void run() {
                openSystem(Settings.ACTION_SOUND_SETTINGS);
            }
        });
        addRow("Network", "Wi-Fi and Ethernet", "", new Runnable() {
            @Override
            public void run() {
                openSystem(Settings.ACTION_WIFI_SETTINGS);
            }
        });
        addRow("Apps", "Installed apps and their permissions", "", new Runnable() {
            @Override
            public void run() {
                openSystem(Settings.ACTION_APPLICATION_SETTINGS);
            }
        });
        addRow("Device info", "Model, software version and storage", "", new Runnable() {
            @Override
            public void run() {
                openSystem(Settings.ACTION_DEVICE_INFO_SETTINGS);
            }
        });
        View focus = firstRow;
        for (int i = 0; keep != null && i < list.getChildCount(); i++) {
            View c = list.getChildAt(i);
            if (keep.equals(c.getTag())) focus = c;
        }
        if (focus != null) focus.requestFocus();
    }

    private void section(String name) {
        TextView t = new TextView(this);
        t.setText(name.toUpperCase());
        t.setTextColor(Ui.DIM);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setLetterSpacing(0.15f);
        t.setPadding(Ui.dp(this, 22), Ui.dp(this, 12), 0, Ui.dp(this, 4));
        list.addView(t);
    }

    private boolean granted(String permission) {
        return checkPermission(permission, Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean overlayGranted() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
    }

    /** Packages that answer the Home intent, except this launcher. */
    private List<String> otherLaunchers() {
        PackageManager pm = getPackageManager();
        Set<String> pkgs = new TreeSet<String>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
            if (!ri.activityInfo.packageName.equals(getPackageName())) pkgs.add(ri.activityInfo.packageName);
        }
        return new ArrayList<String>(pkgs);
    }

    private boolean isDefaultHome() {
        ResolveInfo ri = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo.packageName.equals(getPackageName());
    }

    /** Android's "Default home app" page, where the Home app is picked. */
    private void openDefaultHome() {
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Open Settings > Apps > Default apps > Home app and pick Hello TV",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openOverlayPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            openAppDetails();
        }
    }

    /** This app's page in Settings, where its permissions are listed. */
    /** Opens one of the TV's own Settings pages. */
    private void openSystem(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "This page is not on this TV", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppDetails() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null)));
    }

    private void openWireGuard() {
        Intent i = getPackageManager().getLeanbackLaunchIntentForPackage("com.wireguard.android");
        if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.wireguard.android");
        if (i == null) {
            Toast.makeText(this, "WireGuard app is not installed", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(i);
    }

    /**
     * Stops the other launchers' background processes. Android does not let an ordinary app
     * force-stop another app, so install.sh does the full version over adb.
     */
    private void stopOtherLaunchers() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        List<String> others = otherLaunchers();
        for (String pkg : others) {
            am.killBackgroundProcesses(pkg);
        }
        Toast.makeText(this, "Stopped background processes of " + others.size() + " other launcher(s)",
                Toast.LENGTH_LONG).show();
    }

    private void addRow(String name, String detail, String value, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), Ui.dp(this, 10));
        row.setFocusable(true);
        row.setClickable(action != null);
        row.setTag(name); // lets rebuild() find this row again and keep its focus

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextColor(Ui.TEXT);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        text.addView(n);
        TextView d = new TextView(this);
        d.setText(detail);
        d.setTextColor(Ui.DIM);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        text.addView(d);
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (value.length() > 0) {
            TextView v = new TextView(this);
            if (value.equals("ON") || value.equals("OFF")) {
                // On/off rows show a button: green when on, grey when off.
                boolean on = value.equals("ON");
                v.setText(value);
                v.setGravity(Gravity.CENTER);
                v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                v.setTypeface(null, android.graphics.Typeface.BOLD);
                v.setTextColor(on ? 0xFF062B14 : 0xFFE5E7EB);
                android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
                pill.setCornerRadius(Ui.dp(this, 20));
                pill.setColor(on ? Ui.GREEN : 0xFF4B5563);
                v.setBackground(pill);
                v.setMinWidth(Ui.dp(this, 96));
                v.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
                row.addView(v, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            } else {
                v.setText(value);
                v.setTextColor(value.equals("NO") || value.equals("NOT SET") || value.equals("SETUP") ? Ui.AMBER
                        : value.equals("-") ? Ui.DIM : Ui.GREEN);
                v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                row.addView(v, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
        }

        Ui.setBg(row, Ui.ring(this, 16, Color.TRANSPARENT, false));
        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean hasFocus) {
                Ui.setBg((LinearLayout) view, Ui.ring(SettingsActivity.this, 16, Color.TRANSPARENT, hasFocus));
            }
        });
        if (action != null) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    action.run();
                }
            });
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 4);
        list.addView(row, lp);
        if (firstRow == null) firstRow = row;
    }
}
