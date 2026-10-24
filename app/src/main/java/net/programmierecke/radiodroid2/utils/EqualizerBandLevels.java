/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The pure part of the equalizer: how the band levels are stored and how
 * they are clamped to the range the device supports.
 *
 * <p>The device dependent part lives in the activity. This class has no
 * Android dependency at all, so it can be unit tested.</p>
 */
public final class EqualizerBandLevels {

    private EqualizerBandLevels() {
    }

    /**
     * Encodes the band levels into the string that is written into the
     * preferences.
     *
     * <p>The format is a comma separated list of the levels in millibel
     * relative to the maximum, for example {@code "0,1500,-300"}.</p>
     */
    @NonNull
    public static String encode(@NonNull int[] levels) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < levels.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(levels[i]);
        }
        return builder.toString();
    }

    /**
     * Decodes the band levels from the preferences.
     *
     * <p>A malformed or missing value yields an empty array, which the caller
     * reads as "all bands at the default level".</p>
     */
    @NonNull
    public static int[] decode(@Nullable String encoded) {
        if (encoded == null || encoded.trim().isEmpty()) {
            return new int[0];
        }
        String[] parts = encoded.split(",");
        int[] levels = new int[parts.length];
        int count = 0;
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int value;
            try {
                value = Integer.parseInt(trimmed);
            } catch (NumberFormatException e) {
                // A single broken value must not lose the whole list.
                continue;
            }
            levels[count++] = value;
        }
        if (count == levels.length) {
            return levels;
        }
        int[] trimmedLevels = new int[count];
        System.arraycopy(levels, 0, trimmedLevels, 0, count);
        return trimmedLevels;
    }

    /** Restricts a level to the range the device supports. */
    public static int clamp(int level, int minLevel, int maxLevel) {
        if (level < minLevel) {
            return minLevel;
        }
        if (level > maxLevel) {
            return maxLevel;
        }
        return level;
    }

    /**
     * Fits a stored band level list onto the bands of the device.
     *
     * <p>When the device has more bands than the stored list, the missing
     * bands keep the default level of zero. When it has fewer, the surplus
     * is dropped.</p>
     */
    @NonNull
    public static int[] fitToBands(@Nullable int[] stored, int bandCount, int minLevel, int maxLevel) {
        if (bandCount <= 0) {
            return new int[0];
        }
        int[] result = new int[bandCount];
        int defaultLevel = clamp(0, minLevel, maxLevel);
        for (int i = 0; i < bandCount; i++) {
            result[i] = defaultLevel;
        }
        if (stored == null) {
            return result;
        }
        int copy = Math.min(stored.length, bandCount);
        for (int i = 0; i < copy; i++) {
            result[i] = clamp(stored[i], minLevel, maxLevel);
        }
        return result;
    }

    /**
     * Converts a level to the percentage the slider uses.
     *
     * @param level      the level in millibel.
     * @param minLevel   the lowest level of the device.
     * @param maxLevel   the highest level of the device.
     */
    public static int toPercent(int level, int minLevel, int maxLevel) {
        if (maxLevel <= minLevel) {
            return 50;
        }
        int span = maxLevel - minLevel;
        int offset = level - minLevel;
        int percent = (offset * 100) / span;
        if (percent < 0) {
            return 0;
        }
        if (percent > 100) {
            return 100;
        }
        return percent;
    }

    /**
     * Converts a slider percentage back to a level.
     */
    public static int fromPercent(int percent, int minLevel, int maxLevel) {
        int clamped = percent;
        if (clamped < 0) {
            clamped = 0;
        }
        if (clamped > 100) {
            clamped = 100;
        }
        int span = maxLevel - minLevel;
        return clamp(minLevel + (span * clamped) / 100, minLevel, maxLevel);
    }
}
