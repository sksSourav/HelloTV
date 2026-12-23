package app.minilauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.KeyEvent;

/**
 * Every key press passes through here: from the accessibility service (any screen) or, without it, from Home.
 * F9-F12 open apps. F5-F8 are Hello Remote's way to say what it did without the stick: a signal sent by infrared
 * or Wi-Fi, the TV's mute pressed, the TV's volume pressed. Other keys are only used to blink the Bluetooth icon.
 */
final class RemoteInput {
    /** Keep these four in step with KeyRouter in Hello Remote. */
    static final int INFRARED_SENT = KeyEvent.KEYCODE_F5, WIFI_SENT = KeyEvent.KEYCODE_F6;
    static final int TV_MUTE = KeyEvent.KEYCODE_F7, TV_VOLUME = KeyEvent.KEYCODE_F8;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static long lastTime;
    private static int lastKey;

    private RemoteInput() {}

    /** True when the key was meant for the launcher and must go no further. */
    static boolean onKey(Context c, KeyEvent e) {
        int key = e.getKeyCode();
        boolean press = e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0;
        if (key >= KeyEvent.KEYCODE_F5 && key <= KeyEvent.KEYCODE_F8) {
            if (press) hint(key);
            return true;
        }
        String app = AppLink.idForKey(key);
        // the service and Home both see a key that is passed on; count it once
        if (press && (e.getEventTime() != lastTime || key != lastKey)) {
            lastTime = e.getEventTime();
            lastKey = key;
            InputDevice d = e.getDevice();
            if (d != null && !d.isVirtual()) Radios.used(Radios.BLUETOOTH);
            if (key == KeyEvent.KEYCODE_VOLUME_MUTE) checkMute(c.getApplicationContext());
            if (key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN) {
                Mute.tvVolumePressed();
                Overlay.muteChanged();
            }
        }
        if (app == null) return false;
        if (press) AppLink.open(c, app);
        return true;
    }

    private static void hint(int key) {
        if (key == INFRARED_SENT) {
            Radios.used(Radios.INFRARED);
        } else if (key == WIFI_SENT) {
            Radios.used(Radios.WIFI);
        } else {
            if (key == TV_MUTE) Mute.tvMutePressed();
            else Mute.tvVolumePressed();
            Overlay.muteChanged();
        }
    }

    /** The stick either mutes itself, or passes the key to the TV over HDMI and notices nothing. */
    private static void checkMute(final Context c) {
        final boolean before = Mute.stickMuted(c);
        UI.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (Mute.stickMuted(c) == before) Mute.tvMutePressed();
                Overlay.muteChanged();
            }
        }, 400);
    }
}
