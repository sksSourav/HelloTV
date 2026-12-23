package app.minilauncher;

import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** The Wi-Fi, Bluetooth and infrared icons of Hello Remote: grey off, blue on, three white blinks when used. */
final class Radios {
    static final int WIFI = 0, BLUETOOTH = 1, INFRARED = 2;
    private static final int OFF = 0xFF5B616B, FLASH = 0xFFFFFFFF, DARK = 0xFF17345F;
    private static final int[] ICON = {R.drawable.ic_wifi, R.drawable.ic_bt, R.drawable.ic_ir};
    private static final long ON_MS = 130, GAP_MS = 110;

    interface Listener {
        void onUsed(int radio);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final List<Listener> LISTENERS = new ArrayList<Listener>();
    /** The stick has no infrared of its own. The icon turns on once Hello Remote says that it used it. */
    private static boolean infraredSeen;

    private Radios() {}

    static void listen(Listener l) { if (!LISTENERS.contains(l)) LISTENERS.add(l); }
    static void forget(Listener l) { LISTENERS.remove(l); }

    /** May be called from any thread. */
    static void used(final int radio) {
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (radio == INFRARED) infraredSeen = true;
                for (Listener l : new ArrayList<Listener>(LISTENERS)) l.onUsed(radio);
            }
        });
    }

    static boolean isOn(Context c, int radio) {
        try {
            if (radio == INFRARED) return infraredSeen;
            if (radio == BLUETOOTH) {
                BluetoothManager bm = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
                return bm != null && bm.getAdapter() != null && bm.getAdapter().isEnabled();
            }
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && !nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
            return false;
        } catch (RuntimeException e) {
            return false; // no permission for this on some TVs
        }
    }

    /** The three icons next to each other. */
    static final class Row extends LinearLayout {
        private final ImageView[] icons = new ImageView[ICON.length];
        private final int[] step = new int[ICON.length];

        private final int off;

        Row(Context c) {
            this(c, false);
        }

        /** overVideo: no box behind the icons, so they get a dark edge, and the ones that are off are lighter. */
        Row(Context c, boolean overVideo) {
            super(c);
            off = overVideo ? 0xFFB4BAC4 : OFF;
            int edge = overVideo ? Ui.dp(c, 2) : 0;
            setGravity(android.view.Gravity.CENTER);
            for (int i = 0; i < icons.length; i++) {
                icons[i] = overVideo ? new Outline.Icon(c) : new ImageView(c);
                icons[i].setPadding(edge, edge, edge, edge);
                icons[i].setImageResource(ICON[i]);
                LayoutParams lp = new LayoutParams(Ui.dp(c, 15) + 2 * edge, Ui.dp(c, 15) + 2 * edge);
                if (i > 0) lp.leftMargin = Ui.dp(c, 6);
                addView(icons[i], lp);
            }
            refresh();
        }

        /** Shows which radios are on. */
        void refresh() {
            for (int i = 0; i < icons.length; i++) {
                if (step[i] == 0) icons[i].setColorFilter(isOn(getContext(), i) ? Ui.ACCENT : off);
            }
        }

        void blink(int radio) {
            boolean idle = step[radio] == 0;
            step[radio] = 6;
            if (idle) next(radio);
        }

        private void next(final int radio) {
            if (step[radio] == 0) {
                refresh();
                return;
            }
            boolean on = step[radio] % 2 == 0;
            step[radio]--;
            icons[radio].setColorFilter(on ? FLASH : DARK);
            UI.postDelayed(new Runnable() {
                @Override
                public void run() {
                    next(radio);
                }
            }, on ? ON_MS : GAP_MS);
        }
    }
}
