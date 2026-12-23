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

    /** A reply other than 200. */
    static final class HttpError extends IOException {
        final int code;

        HttpError(int code, String address) {
            super("HTTP " + code + " for " + address);
            this.code = code;
        }
    }

    /** Opens a GET request. Throws HttpError for any response other than 200. The caller disconnects. */
    static HttpURLConnection open(String address) throws IOException {
        return open(address, null, null);
    }

    private static HttpURLConnection open(String address, String header, String value) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
        if (header != null) {
            con.setRequestProperty(header, value);
            con.setInstanceFollowRedirects(false); // the key goes to this address only
        }
        con.setConnectTimeout(10000);
        con.setReadTimeout(15000);
        int code = con.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            con.disconnect();
            throw new HttpError(code, address);
        }
        return con;
    }

    /** Largest text body accepted (feeds and weather are a few KB). Bigger responses are refused. */
    static final int MAX_TEXT_BYTES = 512 * 1024;

    /** The whole body as UTF-8 text, at most MAX_TEXT_BYTES. Throws IOException if it is larger. */
    static String readText(String address) throws IOException {
        return readText(address, null, null);
    }

    /** The same, with one request header. */
    static String readText(String address, String header, String value) throws IOException {
        HttpURLConnection con = open(address, header, value);
        try {
            long declared = con.getContentLengthLong();
            if (declared > MAX_TEXT_BYTES) throw new IOException("Response too large: " + address);
            InputStream in = con.getInputStream();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_TEXT_BYTES) throw new IOException("Response too large: " + address);
                }
                return new String(out.toByteArray(), "UTF-8");
            } finally {
                in.close();
            }
        } finally {
            con.disconnect();
        }
    }
}
