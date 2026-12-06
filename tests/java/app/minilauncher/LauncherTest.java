package app.minilauncher;

import io.nayuki.qrcodegen.QrCode;

/** Plain-Java checks for the launcher's pure helpers. Run with ./test.sh. No Android needed. */
public final class LauncherTest {
    private static int failures;
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) {
        // Weather codes
        check("Clear".equals(Weather.describe(0)), "code 0 is Clear");
        check("Partly cloudy".equals(Weather.describe(2)), "code 2 is Partly cloudy");
        check("Cloudy".equals(Weather.describe(3)), "code 3 is Cloudy");
        check("Fog".equals(Weather.describe(45)), "code 45 is Fog");
        check("Rain".equals(Weather.describe(63)), "code 63 is Rain");
        check("Snow".equals(Weather.describe(73)), "code 73 is Snow");
        check("Showers".equals(Weather.describe(81)), "code 81 is Showers");
        check("Thunderstorm".equals(Weather.describe(95)), "code 95 is Thunderstorm");
        check("Mixed".equals(Weather.describe(4)), "unassigned codes fall back to Mixed");

        // Wi-Fi text
        check(WifiCode.valid("Home", "password1"), "normal network and password are valid");
        check(!WifiCode.valid("", "password1"), "empty network name is rejected");
        check(!WifiCode.valid(repeat('x', 33), "password1"), "33-character network name is rejected");
        check(!WifiCode.valid("Home", "short"), "7-character password is rejected");
        check(!WifiCode.valid("Home", repeat('p', 64)), "64-character password is rejected");
        check("WIFI:T:WPA;S:Home;P:password1;;".equals(WifiCode.payload("Home", "password1")),
                "plain payload format");
        check(WifiCode.payload("a;b:c,d\\e\"f", "p;w").equals("WIFI:T:WPA;S:a\\;b\\:c\\,d\\\\e\\\"f;P:p\\;w;;"),
                "special characters are escaped");

        // QR code: the payload encodes at the highest error correction the launcher uses
        QrCode qr = QrCode.encodeText(WifiCode.payload("Home", "password1"), QrCode.Ecc.HIGH);
        check(qr.size >= 21 && qr.size % 4 == 1, "QR code has a valid size");
        check(qr.getModule(0, 0) && qr.getModule(6, 0), "finder pattern is present in the top-left corner");

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) System.exit(1);
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
