package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.os.Build;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the runtime notification permission.
 */
class NotificationPermissionHelperTest {

    @Test
    @DisplayName("Before Android 13 no runtime request is needed")
    void noRequestBeforeAndroid13() {
        assertFalse(NotificationPermissionHelper.isSupported(Build.VERSION_CODES.LOLLIPOP));
        assertFalse(NotificationPermissionHelper.isSupported(Build.VERSION_CODES.S_V2));
        assertFalse(NotificationPermissionHelper.shouldRequest(Build.VERSION_CODES.S_V2, false));
    }

    @Test
    @DisplayName("From Android 13 the permission has to be requested")
    void requestFromAndroid13() {
        assertTrue(NotificationPermissionHelper.isSupported(Build.VERSION_CODES.TIRAMISU));
        assertTrue(NotificationPermissionHelper.shouldRequest(Build.VERSION_CODES.TIRAMISU, false));
    }

    @Test
    @DisplayName("A granted permission is never requested again")
    void grantedPermissionIsNotRequested() {
        assertFalse(NotificationPermissionHelper.shouldRequest(Build.VERSION_CODES.TIRAMISU, true));
        assertFalse(NotificationPermissionHelper.shouldRequest(Build.VERSION_CODES.UPSIDE_DOWN_CAKE, true));
    }
}
