package app.minilauncher;

import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/** Whether the sound is off now (see MuteState), and telling the red icons when that may have changed. */
final class Mute {
    /** The stick needs a moment to act on a key. */
    private static final long SETTLE_MS = 400;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final MuteState STATE = new MuteState();
    private static Context app;

    private static final Runnable SETTLED = new Runnable() {
        @Override
        public void run() {
            STATE.settled(stickMuted(app));
            Radios.muteChanged();
        }
    };

    private Mute() {}

    static void tvMutePressed() {
        STATE.tvMutePressed();
        Radios.muteChanged();
    }

    static void tvVolumePressed() {
        STATE.volumePressed();
        Radios.muteChanged();
    }

    static void stickMutePressed(Context c) {
        app = c.getApplicationContext();
        STATE.stickMutePressed(stickMuted(app));
        settleLater();
    }

    static void stickVolumePressed(Context c) {
        app = c.getApplicationContext();
        STATE.volumePressed();
        settleLater();
    }

    private static void settleLater() {
        UI.removeCallbacks(SETTLED);
        UI.postDelayed(SETTLED, SETTLE_MS);
    }

    static boolean isMuted(Context c) { return STATE.isMuted(stickMuted(c)); }

    private static boolean stickMuted(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && am.isStreamMute(AudioManager.STREAM_MUSIC)) return true;
        return !am.isVolumeFixed() && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
    }
}
