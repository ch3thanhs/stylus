package app.stylus.extension.rampageroad.patches;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

@SuppressWarnings("unused")
public final class BlackSideBars extends FrameLayout {
    private BlackSideBars(Activity activity) {
        super(activity);
        setBackgroundColor(Color.BLACK);
    }

    public static void attach(Activity activity, View player) {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attributes = activity.getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            activity.getWindow().setAttributes(attributes);
        }
        BlackSideBars frame = new BlackSideBars(activity);
        frame.addView(player, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        activity.setContentView(frame);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        // Preserve the legacy Android viewport without stretching Unity.
        int height = MeasureSpec.getSize(heightSpec);
        int width = Math.min(MeasureSpec.getSize(widthSpec), Math.round(height * 1.86f));
        getChildAt(0).getLayoutParams().width = width;
        super.onMeasure(widthSpec, heightSpec);
    }
}
