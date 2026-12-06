package app.minilauncher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Fetches a random photo for the faint Home background. Downloads off the UI thread, calls back on it. */
final class Wallpaper {
    interface Callback {
        /** Null when the download failed, so the previous photo stays up. */
        void onWallpaper(Bitmap b);
    }

    // picsum.photos gives a new random photo per request; the timestamp stops caching.
    private static final String URL_BASE = "https://picsum.photos/1280/720?t=";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Wallpaper() {}

    static void fetch(final Callback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap b = download();
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onWallpaper(b);
                    }
                });
            }
        }).start();
    }

    private static Bitmap download() {
        HttpURLConnection con = null;
        InputStream in = null;
        try {
            con = (HttpURLConnection) new URL(URL_BASE + System.currentTimeMillis()).openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            in = con.getInputStream();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565; // half the memory of ARGB_8888
            return BitmapFactory.decodeStream(in, null, o);
        } catch (Exception e) {
            Log.w(Vpn.TAG, "wallpaper failed: " + e);
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
            if (con != null) con.disconnect();
        }
    }
}
