package net.programmierecke.radiodroid2.utils;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

/**
 * Runtime permission handling for {@link Manifest.permission#POST_NOTIFICATIONS}.
 *
 * <p>Starting with Android 13 (API 33) a notification is only shown after the
 * user granted the runtime permission. The permission is declared in the
 * manifest but has to be requested explicitly, otherwise the playback
 * notification is silently never displayed.
 */
public final class NotificationPermissionHelper {

    private NotificationPermissionHelper() {
    }

    /**
     * @return true when the platform requires a runtime request
     */
    public static boolean isSupported(int sdkInt) {
        return sdkInt >= Build.VERSION_CODES.TIRAMISU;
    }

    /**
     * @return true when the notification permission is granted (or not needed)
     */
    public static boolean isGranted(Context context) {
        if (!isSupported(Build.VERSION.SDK_INT)) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * @return true when the permission still has to be requested
     */
    public static boolean shouldRequest(int sdkInt, boolean granted) {
        return isSupported(sdkInt) && !granted;
    }
}
