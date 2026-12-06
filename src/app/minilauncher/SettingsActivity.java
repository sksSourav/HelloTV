package app.minilauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.EditText;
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
    private LinearLayout list;
    private View firstRow;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 72), Ui.dp(this, 28), Ui.dp(this, 72), Ui.dp(this, 28));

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
    protected void onResume() {
        super.onResume();
        rebuild(); // permissions and the default launcher can change while this screen is open
    }

    /** Redraws every row from the current state, so a change shows at once. */
    private void rebuild() {
        list.removeAllViews();
        firstRow = null;

        section("Launcher");
        boolean home = isDefaultHome();
        addRow("Default launcher", home
                        ? "Mini Launcher is the Home screen. Press OK to stop other launchers in the background"
                        : "Opens the Default home app page. Pick Mini Launcher",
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
        boolean overlay = overlayGranted();
        boolean wifiSet = WifiCode.valid(prefs.wifiSsid(), prefs.wifiPass());
        addRow("Wi-Fi QR code", wifiSet
                        ? "Scan-to-join code in the top-right box, next to the stats"
                        : "Enter the Wi-Fi name and password below first",
                !wifiSet ? "SETUP" : prefs.wifiQrOn() ? "ON" : "OFF", new Runnable() {
                    @Override
                    public void run() {
                        if (!WifiCode.valid(prefs.wifiSsid(), prefs.wifiPass())) {
                            Toast.makeText(SettingsActivity.this,
                                    "Enter the Wi-Fi name and password below first", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        prefs.setWifiQrOn(!prefs.wifiQrOn());
                        rebuild();
                    }
                });
        addRow("Wi-Fi network name", "Type it with the TV's keyboard. Up to 32 characters",
                prefs.wifiSsid().length() > 0 ? prefs.wifiSsid() : "NOT SET", new Runnable() {
                    @Override
                    public void run() {
                        askWifi("Wi-Fi network name", prefs.wifiSsid(), false);
                    }
                });
        addRow("Wi-Fi password", "8 to 63 characters. Shown as dots on screen",
                prefs.wifiPass().length() > 0 ? "SET" : "NOT SET", new Runnable() {
                    @Override
                    public void run() {
                        askWifi("Wi-Fi password", prefs.wifiPass(), true);
                    }
                });
        addRow("VPN over other apps", overlay
                        ? "Small VPN status shown over movies and other apps"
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
        addRow("Ads and trackers blocker", AdBlock.granted(this)
                        ? "Blocks ad and tracker domains for the whole TV, using AdGuard DNS"
                        : "Needs a one-time setup from a computer. Press OK to see the command",
                !AdBlock.granted(this) ? "SETUP" : AdBlock.on(this) ? "ON" : "OFF", new Runnable() {
                    @Override
                    public void run() {
                        if (!AdBlock.granted(SettingsActivity.this)) {
                            Toast.makeText(SettingsActivity.this,
                                    "Run once on a computer: " + AdBlock.GRANT_COMMAND, Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (!AdBlock.set(SettingsActivity.this, !AdBlock.on(SettingsActivity.this))) {
                            Toast.makeText(SettingsActivity.this, "Could not change Private DNS",
                                    Toast.LENGTH_SHORT).show();
                        }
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
        if (firstRow != null) firstRow.requestFocus();
    }

    /** Asks for the Wi-Fi name or password. The TV's keyboard opens with the field. */
    private void askWifi(final String title, String current, final boolean password) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(Ui.TEXT);
        input.setText(current);
        input.setInputType(password
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        saveWifi(password, input.getText().toString());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveWifi(boolean password, String value) {
        if (password) {
            prefs.setWifiPass(value);
        } else {
            prefs.setWifiSsid(value);
        }
        if (!WifiCode.valid(prefs.wifiSsid(), prefs.wifiPass())) {
            Toast.makeText(this, "Name: 1-32 characters. Password: 8-63 characters.", Toast.LENGTH_LONG).show();
        }
        rebuild();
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
            Toast.makeText(this, "Open Settings > Apps > Default apps > Home app and pick Mini Launcher",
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
