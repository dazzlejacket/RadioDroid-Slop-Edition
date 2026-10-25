package net.programmierecke.radiodroid2.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.Equalizer;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The equalizer of the app.
 *
 * <p>The effect of the platform is attached to the global output, so it stays
 * in place while the app runs. Before this class existed the effect was
 * created by the screen with the sliders and released again when the screen
 * was closed, so the equalizer stopped working as soon as the user left the
 * screen.</p>
 *
 * <p>The levels and the enabled state are stored, so the equalizer is put
 * back into the state the user chose when the app starts.</p>
 */
public class AppEqualizer {

    private static final String TAG = "AppEqualizer";

    /** The session id 0 attaches the effect to the global output mix. */
    private static final int GLOBAL_SESSION = 0;

    /** The name of the preferences file the equalizer stores its state in. */
    public static final String PREFS_NAME = "radiodroid_equalizer";

    /** The key of the enabled state. */
    public static final String PREF_ENABLED = "settings_equalizer_enabled";

    /** The key of the band levels. */
    public static final String PREF_LEVELS = "settings_equalizer_levels";

    private static AppEqualizer instance;

    @Nullable
    private Equalizer equalizer;

    private AppEqualizer() {
    }

    /** The one equalizer of the app. */
    @NonNull
    public static synchronized AppEqualizer getInstance() {
        if (instance == null) {
            instance = new AppEqualizer();
        }
        return instance;
    }

    /**
     * Whether the device has a usable equalizer.
     */
    public boolean isSupported() {
        Equalizer effect = null;
        try {
            effect = new Equalizer(0, GLOBAL_SESSION);
            return effect.getNumberOfBands() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            releaseQuietly(effect);
        }
    }

    /**
     * Puts the equalizer into the state that the user chose.
     *
     * <p>This is called when the app starts, so that the equalizer works
     * again after the app was closed.</p>
     */
    public void applyStoredState(@NonNull Context context) {
        if (!isEnabled(context)) {
            detach();
            return;
        }

        Equalizer effect = attach();
        if (effect == null) {
            return;
        }

        int[] range = readBandLevelRange(effect);
        int bandCount = getBandCount(effect);
        int[] stored = EqualizerBandLevels.decode(getPreferences(context).getString(PREF_LEVELS, null));
        int[] levels = EqualizerBandLevels.fitToBands(stored, bandCount, range[0], range[1]);

        for (int band = 0; band < bandCount; band++) {
            try {
                effect.setBandLevel((short) band, (short) levels[band]);
            } catch (Exception e) {
                // A band the device refuses is simply left alone.
            }
        }

        try {
            effect.setEnabled(true);
        } catch (Exception e) {
            AppLog.w(TAG, "The equalizer could not be switched on: " + e.getMessage());
        }
    }

    /**
     * Switches the equalizer on or off and remembers the choice.
     */
    public void setEnabled(@NonNull Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(PREF_ENABLED, enabled).apply();

        if (enabled) {
            applyStoredState(context);
        } else {
            detach();
        }
    }

    /**
     * Stores the band levels and puts them on the device.
     *
     * @param levels the level of every band.
     */
    public void setLevels(@NonNull Context context, @NonNull int[] levels) {
        getPreferences(context).edit()
                .putString(PREF_LEVELS, EqualizerBandLevels.encode(levels))
                .apply();

        Equalizer effect = attach();
        if (effect == null) {
            return;
        }

        int[] range = readBandLevelRange(effect);
        int bandCount = getBandCount(effect);
        int[] fitted = EqualizerBandLevels.fitToBands(levels, bandCount, range[0], range[1]);

        for (int band = 0; band < bandCount; band++) {
            try {
                effect.setBandLevel((short) band, (short) fitted[band]);
            } catch (Exception e) {
                // A band the device refuses is simply left alone.
            }
        }
    }

    /**
     * The levels of the bands as they are stored.
     */
    @NonNull
    public int[] getStoredLevels(@NonNull Context context) {
        return EqualizerBandLevels.decode(getPreferences(context).getString(PREF_LEVELS, null));
    }

    /** Whether the user switched the equalizer on. */
    public boolean isEnabled(@NonNull Context context) {
        return getPreferences(context).getBoolean(PREF_ENABLED, false);
    }

    /**
     * The effect of the platform, attached to the global output.
     *
     * @return the effect, or {@code null} when the device has none.
     */
    @Nullable
    public Equalizer attach() {
        if (equalizer != null) {
            return equalizer;
        }

        try {
            Equalizer effect = new Equalizer(0, GLOBAL_SESSION);
            if (effect.getNumberOfBands() <= 0) {
                releaseQuietly(effect);
                return null;
            }
            equalizer = effect;
            return equalizer;
        } catch (Exception e) {
            AppLog.w(TAG, "The device has no usable equalizer: " + e.getMessage());
            return null;
        }
    }

    /** Detaches the effect, so that the sound is not changed any more. */
    public void detach() {
        if (equalizer != null) {
            try {
                equalizer.setEnabled(false);
            } catch (Exception e) {
                // Some devices refuse to toggle the effect while it is attached.
            }
            releaseQuietly(equalizer);
            equalizer = null;
        }
    }

    /** The level range of the device as {min, max}. */
    @NonNull
    public int[] readBandLevelRange() {
        Equalizer effect = equalizer;
        if (effect == null) {
            return new int[]{-1500, 1500};
        }
        return readBandLevelRange(effect);
    }

    /** The number of bands the device offers. */
    public int getBandCount() {
        Equalizer effect = equalizer;
        if (effect == null) {
            return 0;
        }
        return getBandCount(effect);
    }

    /** The centre frequency of a band, or an empty string. */
    @NonNull
    public String getBandLabel(int band) {
        Equalizer effect = equalizer;
        if (effect == null) {
            return "";
        }
        try {
            int millibel = effect.getCenterFreq((short) band) / 100;
            return millibel > 0 ? millibel + " Hz" : "";
        } catch (Exception e) {
            return "";
        }
    }

    /** The level of a band as the device has it. */
    public int getBandLevel(int band) {
        Equalizer effect = equalizer;
        if (effect == null) {
            return 0;
        }
        try {
            return effect.getBandLevel((short) band);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Puts a level on a band of the device. */
    public void setBandLevel(int band, int level) {
        Equalizer effect = equalizer;
        if (effect == null) {
            return;
        }
        try {
            effect.setBandLevel((short) band, (short) level);
        } catch (Exception e) {
            // A band the device refuses is simply left alone.
        }
    }

    @NonNull
    private static SharedPreferences getPreferences(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    private static int[] readBandLevelRange(@NonNull Equalizer effect) {
        try {
            short[] range = effect.getBandLevelRange();
            if (range != null && range.length == 2 && range[0] <= range[1]) {
                return new int[]{range[0], range[1]};
            }
        } catch (Exception e) {
            // Fall through to the default range.
        }
        return new int[]{-1500, 1500};
    }

    private static int getBandCount(@NonNull Equalizer effect) {
        try {
            return effect.getNumberOfBands();
        } catch (Exception e) {
            return 0;
        }
    }

    private static void releaseQuietly(@Nullable Equalizer effect) {
        if (effect == null) {
            return;
        }
        try {
            effect.release();
        } catch (Exception e) {
            // Releasing an effect that is already gone is harmless.
        }
    }
}
