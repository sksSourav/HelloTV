package app.minilauncher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shared network plumbing: one small thread pool, and a GET that refuses anything but HTTP 200. */
final class Net {
    /** At most four downloads run at once. Daemon threads, so they never keep the app alive. */
    static final ExecutorService POOL = Executors.newFixedThreadPool(4, new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "minilauncher-net");
            t.setDaemon(true);
            return t;
        }
    });

    private Net() {}

    /** Opens a GET request. Throws IOException for any response other than 200. The caller disconnects. */
    static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(15000);
        int code = con.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            con.disconnect();
            throw new IOException("HTTP " + code + " for " + address);
        }
        return con;
    }

    /** The whole body as UTF-8 text. */
    static String readText(String address) throws IOException {
        HttpURLConnection con = open(address);
        try {
            InputStream in = con.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            in.close();
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            con.disconnect();
        }
    }
}
