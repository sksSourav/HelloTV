package app.minilauncher;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional accessibility service: catches F9-F12 from Hello Remote (Bluetooth) while ANY app is in front and opens
 * Netflix / YouTube / Prime Video / Apple TV. It reads no screen content. Enable it once in
 * Settings > Accessibility > Hello TV. It also hosts the Wi-Fi listener so apps can be started from the background.
 */
public class KeyService extends AccessibilityService {
    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        RemoteLink.ctx = this;
        RemoteLink.start(this);
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        String id = AppLink.idForKey(e.getKeyCode());
        if (id == null) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) AppLink.open(this, id);
        return true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
