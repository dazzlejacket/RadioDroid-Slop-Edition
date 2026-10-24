package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The storage and the conversion of the equalizer band levels.
 */
class EqualizerBandLevelsTest {

    @Test
    void theLevelsAreEncodedAndDecoded() {
        String encoded = EqualizerBandLevels.encode(new int[]{0, 1500, -300});
        assertEquals("0,1500,-300", encoded);
        assertArrayEquals(new int[]{0, 1500, -300}, EqualizerBandLevels.decode(encoded));
    }

    @Test
    void anEmptyValueDecodesToAnEmptyArray() {
        assertEquals(0, EqualizerBandLevels.decode(null).length);
        assertEquals(0, EqualizerBandLevels.decode("").length);
        assertEquals(0, EqualizerBandLevels.decode("   ").length);
    }

    @Test
    void aBrokenValueDoesNotLoseTheWholeList() {
        assertArrayEquals(new int[]{100, 200}, EqualizerBandLevels.decode("100,x,200"));
    }

    @Test
    void aLevelIsClampedToTheRangeOfTheDevice() {
        assertEquals(-1500, EqualizerBandLevels.clamp(-9000, -1500, 1500));
        assertEquals(1500, EqualizerBandLevels.clamp(9000, -1500, 1500));
        assertEquals(0, EqualizerBandLevels.clamp(0, -1500, 1500));
    }

    @Test
    void missingBandsKeepTheDefaultLevel() {
        int[] fitted = EqualizerBandLevels.fitToBands(new int[]{100}, 3, -1500, 1500);
        assertArrayEquals(new int[]{100, 0, 0}, fitted);
    }

    @Test
    void surplusBandsAreDropped() {
        int[] fitted = EqualizerBandLevels.fitToBands(new int[]{100, 200, 300, 400}, 2, -1500, 1500);
        assertArrayEquals(new int[]{100, 200}, fitted);
    }

    @Test
    void storedLevelsOutsideTheRangeOfTheDeviceAreClamped() {
        int[] fitted = EqualizerBandLevels.fitToBands(new int[]{-9000, 9000}, 2, -1000, 1000);
        assertArrayEquals(new int[]{-1000, 1000}, fitted);
    }

    @Test
    void aDeviceWithoutBandsYieldsNoLevels() {
        assertEquals(0, EqualizerBandLevels.fitToBands(new int[]{100}, 0, -1500, 1500).length);
    }

    @Test
    void thePercentIsTheShareOfTheRange() {
        assertEquals(50, EqualizerBandLevels.toPercent(0, -1000, 1000));
        assertEquals(0, EqualizerBandLevels.toPercent(-1000, -1000, 1000));
        assertEquals(100, EqualizerBandLevels.toPercent(1000, -1000, 1000));
    }

    @Test
    void thePercentIsConvertedBackToALevel() {
        assertEquals(0, EqualizerBandLevels.fromPercent(50, -1000, 1000));
        assertEquals(-1000, EqualizerBandLevels.fromPercent(0, -1000, 1000));
        assertEquals(1000, EqualizerBandLevels.fromPercent(100, -1000, 1000));
    }

    @Test
    void anOutOfRangePercentIsClamped() {
        assertEquals(-1000, EqualizerBandLevels.fromPercent(-10, -1000, 1000));
        assertEquals(1000, EqualizerBandLevels.fromPercent(200, -1000, 1000));
    }
}
