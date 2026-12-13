package app.minilauncher;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Lays its one child out at a fixed design size, then scales it to fit the screen, keeping its shape and
 * centring it. Home is designed for 960 x 540 dp, so a 720p stick, a 1080p TV and a 4K TV all show the same
 * layout, just smaller or larger. On the 1920 x 1080 px, 320 dpi TV it is an exact 1:1 fit.
 */
final class FitLayout extends FrameLayout {
    static final int DESIGN_W_DP = 960;
    static final int DESIGN_H_DP = 540;

    FitLayout(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int dw = Ui.dp(getContext(), DESIGN_W_DP);
        int dh = Ui.dp(getContext(), DESIGN_H_DP);
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.measure(MeasureSpec.makeMeasureSpec(dw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dh, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        int dw = Ui.dp(getContext(), DESIGN_W_DP);
        int dh = Ui.dp(getContext(), DESIGN_H_DP);
        float scale = Math.min(w / (float) dw, h / (float) dh);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.layout(0, 0, dw, dh);
            child.setPivotX(0);
            child.setPivotY(0);
            child.setScaleX(scale);
            child.setScaleY(scale);
            child.setTranslationX((w - dw * scale) / 2f);
            child.setTranslationY((h - dh * scale) / 2f);
        }
    }
}
