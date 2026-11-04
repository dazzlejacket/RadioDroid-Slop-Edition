package net.programmierecke.radiodroid2.recording.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Locale;

/**
 * The words of a schedule on the screen.
 *
 * <p>The names of the days come from the calendar of the phone, so that they
 * are written in the language of the user and not in the language of the
 * app.</p>
 */
class ScheduleTextTest {

    @Test
    void everyDayOfTheWeekHasAName() {
        final int[] bits = {
                ScheduleOccurrence.MONDAY, ScheduleOccurrence.TUESDAY,
                ScheduleOccurrence.WEDNESDAY, ScheduleOccurrence.THURSDAY,
                ScheduleOccurrence.FRIDAY, ScheduleOccurrence.SATURDAY,
                ScheduleOccurrence.SUNDAY};
        for (int bit : bits) {
            final String name = ScheduleText.dayName(bit, Locale.GERMAN);
            final String shortName = ScheduleText.dayShortName(bit, Locale.GERMAN);
            assertTrue(name.length() > 0, "the day " + bit + " has no name");
            assertTrue(shortName.length() > 0, "the day " + bit + " has no short name");
            assertTrue(shortName.length() <= name.length(),
                    "the short name of the day " + bit + " is longer than the name");
        }
    }

    @Test
    void theDaysOfAWeekAreNamedInTheLanguageOfTheUser() {
        final int mondayAndWednesday = ScheduleOccurrence.MONDAY | ScheduleOccurrence.WEDNESDAY;
        final String german = ScheduleText.daysOfWeek(mondayAndWednesday, Locale.GERMAN);
        final String english = ScheduleText.daysOfWeek(mondayAndWednesday, Locale.ENGLISH);
        assertFalse(german.equals(english), "the days are the same in every language");
        assertTrue(german.contains(", "), "the days are not separated");
    }

    @Test
    void theTimeOfTheDayIsWrittenWithTwoDigits() {
        assertEquals("08:00", ScheduleText.timeOfDay(8 * 60, Locale.GERMAN));
        assertEquals("23:59", ScheduleText.timeOfDay(23 * 60 + 59, Locale.GERMAN));
    }
}
