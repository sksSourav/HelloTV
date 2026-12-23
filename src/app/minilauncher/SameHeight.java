package app.minilauncher;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** A row of boxes that are all as high as the one with the most text, so none of them has to cut its text. */
final class SameHeight extends LinearLayout {
    SameHeight(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int need = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int w = v.getLayoutParams().width;
            v.measure(w >= 0 ? MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            need = Math.max(need, v.getMeasuredHeight());
        }
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(need, MeasureSpec.EXACTLY));
    }
}
