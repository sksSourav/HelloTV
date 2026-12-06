package app.minilauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

/** Apps pinned to the middle row of Home, in the order they were added. Stored in Prefs. */
final class Pins {
    static final int MAX = 6;

    private Pins() {}

    static List<ComponentName> list(Context c) {
        List<ComponentName> out = new ArrayList<ComponentName>();
        for (String s : new Prefs(c).pinned()) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (cn != null) out.add(cn);
        }
        return out;
    }

    /** Pins the app if it is not pinned yet, unpins it if it is. Returns a message for the user. */
    static String toggle(Context c, ComponentName cn) {
        Prefs p = new Prefs(c);
        List<String> now = p.pinned();
        String key = cn.flattenToString();
        if (now.remove(key)) {
            p.setPinned(now);
            return "Removed from Home";
        }
        if (now.size() >= MAX) {
            return "Home row is full (" + MAX + "). Long-press a pinned app on Home to remove it.";
        }
        now.add(key);
        p.setPinned(now);
        return "Added to Home (" + now.size() + " of " + MAX + ")";
    }

    static CharSequence label(PackageManager pm, ComponentName cn) {
        try {
            return pm.getActivityInfo(cn, 0).loadLabel(pm);
        } catch (PackageManager.NameNotFoundException e) {
            return cn.getPackageName();
        }
    }

    static Drawable icon(PackageManager pm, ComponentName cn) {
        try {
            return pm.getActivityIcon(cn);
        } catch (PackageManager.NameNotFoundException e) {
            return pm.getDefaultActivityIcon();
        }
    }

    /** Launch intent for an app's TV or phone launcher screen, or null if it has none any more. */
    static Intent intent(PackageManager pm, ComponentName cn) {
        String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : cats) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat).setPackage(cn.getPackageName());
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                if (cn.getClassName().equals(ri.activityInfo.name)) {
                    return new Intent(Intent.ACTION_MAIN)
                            .addCategory(cat)
                            .setComponent(cn)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                }
            }
        }
        return null;
    }
}
