package app.minilauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.KeyEvent;

/** Opens streaming apps on request of Hello Remote: by Bluetooth key (F9-F12) or over Wi-Fi (RemoteLink). */
final class AppLink {
    static final String[][] APPS = {
            {"netflix", "com.netflix.ninja"},
            {"youtube", "com.google.android.youtube.tv"},
            {"prime", "com.amazon.amazonvideo.livingroom"},
            {"appletv", "com.apple.atve.androidtv.appletv"}};
    /** F9..F12 = Netflix, YouTube, Prime Video, Apple TV (the same keys Hello Remote sends over Bluetooth). */
    static final int[] KEYS = {KeyEvent.KEYCODE_F9, KeyEvent.KEYCODE_F10, KeyEvent.KEYCODE_F11, KeyEvent.KEYCODE_F12};

    /** The id for a key code, or null. */
    static String idForKey(int keyCode) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i] == keyCode) return APPS[i][0];
        return null;
    }

    /** Opens the app with that id (netflix, youtube, prime, appletv) or an installed package name. True if started. */
    static boolean open(Context c, String id) {
        String pkg = null;
        for (String[] a : APPS) if (a[0].equals(id)) pkg = a[1];
        if (pkg == null && id != null && id.indexOf('.') > 0) pkg = id;
        if (pkg == null) return false;
        try {
            PackageManager pm = c.getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            c.startActivity(i);
            return true;
        } catch (Exception e) { return false; }
    }

    private AppLink() {}
}
