package app.minilauncher;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Tiny Wi-Fi listener for Hello Remote (port 8765). Understands "GET /ping", "GET /launch/<app>" and "LAUNCH <app>".
 * Only devices on the local network (private, link-local or loopback addresses) are answered.
 */
final class RemoteLink {
    static final int PORT = 8765;
    private static ServerSocket server;
    /** Context used to start apps. The key service sets its own, which may start activities from the background. */
    static volatile Context ctx;

    static synchronized void start(Context c) {
        if (ctx == null) ctx = c.getApplicationContext();
        if (server != null && !server.isClosed()) return;
        final ServerSocket s;
        try { s = new ServerSocket(PORT); } catch (Exception e) { return; }
        server = s;
        Thread t = new Thread(() -> {
            while (!s.isClosed()) {
                try { final Socket k = s.accept(); new Thread(() -> serve(k)).start(); }
                catch (Exception e) { break; }
            }
        }, "remote-link");
        t.setDaemon(true);
        t.start();
    }

    private static void serve(Socket k) {
        try (Socket sock = k) {
            InetAddress a = sock.getInetAddress();
            if (!(a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isLoopbackAddress())) return;
            sock.setSoTimeout(3000);
            String line = new BufferedReader(new InputStreamReader(sock.getInputStream())).readLine();
            if (!a.isLoopbackAddress()) Radios.used(Radios.WIFI);
            String reply = handle(line);
            OutputStream o = sock.getOutputStream();
            o.write(("HTTP/1.0 200 OK\r\nContent-Type: text/plain\r\nConnection: close\r\n\r\n" + reply + "\n").getBytes());
            o.flush();
        } catch (Exception ignored) {}
    }

    private static String handle(String line) {
        if (line == null) return "ERR";
        line = line.trim();
        if (line.startsWith("GET /ping")) return "HelloTV";
        String id = null;
        if (line.startsWith("GET /launch/")) id = line.substring(12).split("[ ?]")[0];
        else if (line.startsWith("LAUNCH ")) id = line.substring(7).trim();
        if (id == null) return "ERR";
        Context c = ctx;
        return c != null && AppLink.open(c, id) ? "OK" : "ERR";
    }

    private RemoteLink() {}
}
