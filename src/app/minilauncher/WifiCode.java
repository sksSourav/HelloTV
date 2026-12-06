package app.minilauncher;

/** Wi-Fi join text for the QR code. Plain Java, so it can be tested on a computer. */
final class WifiCode {
    private WifiCode() {}

    /** Network names are 1 to 32 characters; WPA passwords are 8 to 63. */
    static boolean valid(String ssid, String pass) {
        return ssid.length() >= 1 && ssid.length() <= 32 && pass.length() >= 8 && pass.length() <= 63;
    }

    /** The text a phone reads to join the network. WPA covers WPA2 and WPA3 networks. */
    static String payload(String ssid, String pass) {
        return "WIFI:T:WPA;S:" + escape(ssid) + ";P:" + escape(pass) + ";;";
    }

    /** Escapes the characters that have a meaning inside a WIFI: string. */
    static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') sb.append('\\');
            sb.append(ch);
        }
        return sb.toString();
    }
}
