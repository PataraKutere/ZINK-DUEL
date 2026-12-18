package com.zink.duel;

import android.app.Activity;
import android.os.Build;
import android.os.PowerManager;
import android.view.Window;

/** Keep the window policy consistent between the game and the native benchmark. */
final class GameRefreshPolicy {
    private GameRefreshPolicy() {}

    static boolean adaptivePowerBalance(boolean systemPowerSave) {
        return systemPowerSave;
    }

    static void apply(Activity activity) {
        if (Build.VERSION.SDK_INT < 35) return;
        try {
            PowerManager power = activity.getSystemService(PowerManager.class);
            if (power == null) return;
            Window window = activity.getWindow();
            boolean mode = adaptivePowerBalance(power.isPowerSaveMode());
            if (window.isFrameRatePowerSavingsBalanced() != mode) {
                window.setFrameRatePowerSavingsBalanced(mode);
            }
        } catch (RuntimeException | LinkageError e) {
            android.util.Log.w("ZinkDuel", "Optional adaptive refresh policy", e);
        }
    }
}
