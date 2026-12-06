package app.minilauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import io.nayuki.qrcodegen.QrCode;

/**
 * "Scan to join Wi-Fi" code with a small Wi-Fi symbol in the middle. The code uses the highest
 * error correction, so the symbol in the centre does not stop it from scanning.
 */
final class WifiQr extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private QrCode qr;

    WifiQr(Context c) {
        super(c);
    }

    /** Sets the network to show. Leaves the view empty unless both the name and password are set. */
    void setNetwork(String ssid, String pass) {
        qr = null;
        if (ssid.length() > 0 && pass.length() >= 8) {
            qr = QrCode.encodeText("WIFI:T:WPA;S:" + escape(ssid) + ";P:" + escape(pass) + ";;", QrCode.Ecc.HIGH);
        }
        invalidate();
    }

    boolean hasCode() {
        return qr != null;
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

    @Override
    protected void onDraw(Canvas cv) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        cv.drawRect(0, 0, getWidth(), getHeight(), paint);
        if (qr == null) return;

        int quiet = 2; // quiet zone, in modules
        int total = qr.size + 2 * quiet;
        float m = Math.min(getWidth(), getHeight()) / (float) total;
        float ox = (getWidth() - total * m) / 2f;
        float oy = (getHeight() - total * m) / 2f;
        paint.setColor(Color.BLACK);
        for (int y = 0; y < qr.size; y++) {
            for (int x = 0; x < qr.size; x++) {
                if (!qr.getModule(x, y)) continue;
                float left = ox + (x + quiet) * m;
                float top = oy + (y + quiet) * m;
                cv.drawRect(left, top, left + m, top + m, paint);
            }
        }
        drawBadge(cv, getWidth() / 2f, getHeight() / 2f, qr.size * m * 0.22f);
    }

    /** White square in the middle with a black Wi-Fi symbol on it. side is the square's size. */
    private void drawBadge(Canvas cv, float cx, float cy, float side) {
        paint.setColor(Color.WHITE);
        rect.set(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
        cv.drawRoundRect(rect, side * 0.12f, side * 0.12f, paint);

        paint.setColor(Color.BLACK);
        float bx = cx;
        float by = cy + side * 0.2f; // the centre point of the Wi-Fi arcs, near the bottom
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(side * 0.08f);
        float[] radii = {0.16f, 0.30f, 0.44f};
        for (float r : radii) {
            float R = side * r;
            rect.set(bx - R, by - R, bx + R, by + R);
            cv.drawArc(rect, -135, 90, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        cv.drawCircle(bx, by, side * 0.08f, paint);
    }
}
