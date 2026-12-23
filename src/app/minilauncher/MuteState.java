package app.minilauncher;

/**
 * Whether the sound is off, as far as can be known. The stick knows its own state, and that is the truth for the
 * stick. The TV does not say whether it is muted, so for the TV this counts the presses that it hears about.
 */
final class MuteState {
    private boolean tvMuted;
    /** The stick's own state before the first of a few quick presses, and how many there were. */
    private boolean before;
    private int presses;

    boolean isMuted(boolean stickMuted) { return tvMuted || stickMuted; }

    /** Hello Remote muted or unmuted only the TV; the stick itself was not told. */
    void tvMutePressed() { tvMuted = !tvMuted; }

    /** Changing the volume turns the sound back on. */
    void volumePressed() {
        tvMuted = false;
        presses = 0;
    }

    /** The stick got a mute key and has not acted on it yet. Call settled() a moment after the last one. */
    void stickMutePressed(boolean stickMuted) {
        if (presses++ == 0) before = stickMuted;
    }

    /**
     * Normally the stick has muted or unmuted itself, and its own state says it all. A stick that passes the key to
     * the TV over HDMI does not change; then the press was one for the TV.
     */
    void settled(boolean stickMuted) {
        boolean odd = presses % 2 == 1;
        presses = 0;
        if (!odd) return; // pressed twice: all is as it was
        if (stickMuted == before) tvMuted = !tvMuted;
        else tvMuted = false;
    }
}
