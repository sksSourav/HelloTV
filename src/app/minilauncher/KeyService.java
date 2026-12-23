package app.minilauncher;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional accessibility service: sees the remote's keys while ANY app is in front, so the app buttons of Hello Remote
 * work there and the radio icons and mute icon can react (see RemoteInput). It reads no screen content and keeps no
 * record of keys. Enable it once in Settings > Accessibility > Hello TV. It also hosts the Wi-Fi listener so apps can
 * be started from the background.
 */
public class KeyService extends AccessibilityService {
    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        RemoteLink.ctx = this;
        RemoteLink.start(this);
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        return RemoteInput.onKey(this, e);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
