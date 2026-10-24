package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The rule that decides which theme the app uses.
 */
class AppThemeTest {

    @Test
    @DisplayName("The theme of the system is the default")
    void theThemeOfTheSystemIsTheDefault() {
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve(null));
    }

    @Test
    @DisplayName("The value of the user is used")
    void theValueOfTheUserIsUsed() {
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve(AppTheme.SYSTEM));
        assertEquals(AppTheme.LIGHT, AppTheme.resolve(AppTheme.LIGHT));
        assertEquals(AppTheme.DARK, AppTheme.resolve(AppTheme.DARK));
    }

    /**
     * The older version of the app stored the name of the entry of the list.
     * Those names were written by the default of the setting, so they are not
     * a choice of the user and the theme of the system is used for them.
     */
    @Test
    @DisplayName("The names of the older version mean the theme of the system")
    void theNamesOfTheOlderVersionMeanTheThemeOfTheSystem() {
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve("Light"));
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve("Dark"));
    }

    @Test
    @DisplayName("A value that cannot be understood means the theme of the system")
    void anUnknownValueMeansTheThemeOfTheSystem() {
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve(""));
        assertEquals(AppTheme.SYSTEM, AppTheme.resolve("whatever"));
    }
}
