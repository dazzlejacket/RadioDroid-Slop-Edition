package net.programmierecke.radiodroid2.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The theme of the app.
 *
 * <p>The theme follows the setting of the system, unless the user has chosen
 * a theme of his own.</p>
 *
 * <p>The values of the older version of the app were the names of the entries
 * of the list - "Light" and "Dark". Those names were written into the
 * preferences by the default of the setting, so they are not a choice of the
 * user. The theme of the system is used for them.</p>
 *
 * <p>No Android dependency, so the rule can be unit tested.
 */
public final class AppTheme {

    /** The theme of the app follows the setting of the system. */
    public static final String SYSTEM = "system";

    /** The theme of the app is always light. */
    public static final String LIGHT = "light";

    /** The theme of the app is always dark. */
    public static final String DARK = "dark";

    private AppTheme() {
    }

    /**
     * The theme that the app uses for a value of the preference.
     *
     * @param storedValue the value of the preference, may be null
     * @return one of {@link #SYSTEM}, {@link #LIGHT} and {@link #DARK}
     */
    @NonNull
    public static String resolve(@Nullable String storedValue) {
        if (SYSTEM.equals(storedValue) || LIGHT.equals(storedValue) || DARK.equals(storedValue)) {
            return storedValue;
        }
        return SYSTEM;
    }
}
