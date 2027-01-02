package app.stylus.extension.rampageroad.patches;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Build;

@SuppressWarnings("unused")
public final class ExitDialog {
    private ExitDialog() {
    }

    public static void show(Activity activity) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || !activity.hasWindowFocus()) return;

            new AlertDialog.Builder(activity)
                    .setTitle("Exit Rampage Road?")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Exit", (dialog, which) -> {
                        // UnityPlayerActivity.onDestroy calls UnityPlayer.quit().
                        if (Build.VERSION.SDK_INT >= 21) {
                            activity.finishAndRemoveTask();
                        } else {
                            activity.finish();
                        }
                    })
                    .show();
        });
    }
}
