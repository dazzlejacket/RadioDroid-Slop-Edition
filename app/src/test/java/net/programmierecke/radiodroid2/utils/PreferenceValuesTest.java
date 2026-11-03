package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The reading of a number out of the preferences of the app.
 */
class PreferenceValuesTest {

    @Test
    void aNumberStandsForItself() {
        assertEquals(7, PreferenceValues.asInt(7, 0));
        assertEquals(0, PreferenceValues.asInt(0, 99));
    }

    @Test
    void aTextOfDigitsStandsForTheNumber() {
        assertEquals(7, PreferenceValues.asInt("7", 0));
        assertEquals(30, PreferenceValues.asInt("30", 0));
    }

    @Test
    void aTextWithSpacesAroundItStillStandsForTheNumber() {
        assertEquals(12, PreferenceValues.asInt(" 12 ", 0));
    }

    @Test
    void aTextThatHoldsNoNumberFallsBack() {
        assertEquals(5, PreferenceValues.asInt("abc", 5));
        assertEquals(5, PreferenceValues.asInt("", 5));
        assertEquals(5, PreferenceValues.asInt("   ", 5));
    }

    @Test
    void nothingFallsBack() {
        assertEquals(5, PreferenceValues.asInt(null, 5));
    }

    @Test
    void aValueOfAnotherKindFallsBack() {
        assertEquals(5, PreferenceValues.asInt(Boolean.TRUE, 5));
        assertEquals(5, PreferenceValues.asInt(new Object(), 5));
    }

    @Test
    void aLongStandsForItsNumber() {
        assertEquals(9, PreferenceValues.asInt(9L, 0));
    }

    @Test
    void aNumberThatIsTooBigFallsBack() {
        // A number that does not fit is not a number of a setting.
        assertEquals(4, PreferenceValues.asInt("99999999999999", 4));
    }
}
