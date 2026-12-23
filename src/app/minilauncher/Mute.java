package app.minilauncher;

import android.content.Context;
import android.media.AudioManager;
import android.os.Build;

/**
 * Whether the sound is off. The stick knows its own volume. It cannot know that of the TV, so Hello Remote tells it
 * when the TV's mute or volume was pressed, and this keeps count. That count is wrong when the TV is also muted
 * with its own remote; the next volume press puts it right.
 */
final class Mute {
    private static boolean tvMuted;

    private Mute() {}

    static void tvMutePressed() { tvMuted = !tvMuted; }

    /** Changing the volume turns the sound back on. */
    static void tvVolumePressed() { tvMuted = false; }

    static boolean isMuted(Context c) { return tvMuted || stickMuted(c); }

    static boolean stickMuted(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && am.isStreamMute(AudioManager.STREAM_MUSIC)) return true;
        return !am.isVolumeFixed() && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
    }
}
