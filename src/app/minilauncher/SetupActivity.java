package app.minilauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

/**
 * Settings entry point for adb. Protected by android.permission.DUMP (adb shell holds it, apps don't).
 *   am start -n app.minilauncher/.SetupActivity --es tunnel NAME --es clock 24 --es vpn on
 */
public class SetupActivity extends Activity {
    private static final String TAG = Vpn.TAG;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        Prefs p = new Prefs(this);

        String t = in.getStringExtra("tunnel");
        if (t != null) {
            if (t.matches("[A-Za-z0-9_=+.\\-]{1,15}")) {
                p.setTunnel(t);
            } else {
                Log.w(TAG, "rejected tunnel name (1-15 chars of A-Za-z0-9_=+.-)");
            }
        }
        String clock = in.getStringExtra("clock");
        if ("24".equals(clock)) p.setClock24(true);
        else if ("12".equals(clock)) p.setClock24(false);

        String vpn = in.getStringExtra("vpn");
        if ("on".equals(vpn)) p.setWantVpn(true);
        else if ("off".equals(vpn)) p.setWantVpn(false);

        Log.i(TAG, "settings: tunnel=" + p.tunnel() + " clock24=" + p.clock24()
                + " vpn=" + (p.wantVpn() ? "on" : "off"));
        finish();
    }
}
