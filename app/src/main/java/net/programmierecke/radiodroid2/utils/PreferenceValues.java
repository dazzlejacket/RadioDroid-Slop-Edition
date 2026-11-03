package net.programmierecke.radiodroid2.utils;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The reading of a number out of the preferences of the app.
 *
 * <p>A number can stand in the preferences in two ways. A preference that
 * writes a number — the app has its own
 * {@code views/IntEditTextPreference} for that — puts a number in. A
 * preference that writes a text — the ordinary
 * {@code androidx.preference.EditTextPreference} and every
 * {@code ListPreference} do that — puts a text in, even when the text is
 * nothing but digits.</p>
 *
 * <p>Reading a text as a number throws, and the app fell over when a
 * recording was started with the setting of the seconds before the
 * recording in the preferences. The reading therefore accepts both kinds of
 * value.</p>
 */
public final class PreferenceValues {

    private PreferenceValues() {
    }

    /**
     * The number that a value of the preferences holds.
     *
     * @param value    the value, which can be a number or a text.
     * @param fallback the number to return when the value holds no number.
     * @return the number.
     */
    public static int asInt(@Nullable Object value, int fallback) {
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (value instanceof Long) {
            return (int) ((Long) value).longValue();
        }
        if (value instanceof String) {
            final String text = ((String) value).trim();
            if (text.isEmpty()) {
                return fallback;
            }
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    /**
     * Reads a number out of the preferences, whatever way it was stored.
     *
     * @param preferences the preferences of the app.
     * @param key         the key of the setting.
     * @param fallback    the number to return when the setting holds none.
     * @return the number.
     */
    public static int getInt(@NonNull SharedPreferences preferences, @NonNull String key,
                              int fallback) {
        try {
            return preferences.getInt(key, fallback);
        } catch (ClassCastException e) {
            // The setting was stored as a text. The number is in the text.
            try {
                return asInt(preferences.getString(key, null), fallback);
            } catch (ClassCastException ignored) {
                return fallback;
            }
        }
    }
}
