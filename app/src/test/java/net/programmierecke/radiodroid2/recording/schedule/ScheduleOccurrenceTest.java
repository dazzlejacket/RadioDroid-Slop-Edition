package net.programmierecke.radiodroid2.recording.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * The moment at which a scheduled recording fires.
 *
 * <p>The tests check the rules of the way the schedules of the user are put
 * in the calendar of the phone: every day, on the days of the week, only
 * once, and the moment at which the clock of the user is moved.</p>
 */
class ScheduleOccurrenceTest {

    private static final TimeZone BERLIN = TimeZone.getTimeZone("Europe/Berlin");

    /** A moment: Wednesday, the 4th of November 2026, 10:00 in the time zone of Berlin. */
    private static long moment(int year, int month, int day, int hour, int minute) {
        final Calendar calendar = Calendar.getInstance(BERLIN);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    @Test
    void aDailyScheduleFiresTodayWhenTheTimeIsStillAhead() {
        final long now = moment(2026, 11, 4, 10, 0);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 20 * 60,
                ScheduleOccurrence.EVERY_DAY, 0L, now, BERLIN);
        assertEquals(moment(2026, 11, 4, 20, 0), next);
    }

    @Test
    void aDailyScheduleFiresTomorrowWhenTheTimeHasPassed() {
        final long now = moment(2026, 11, 4, 21, 0);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 20 * 60,
                ScheduleOccurrence.EVERY_DAY, 0L, now, BERLIN);
        assertEquals(moment(2026, 11, 5, 20, 0), next);
    }

    @Test
    void aWeeklyScheduleFiresOnTheNextDayThatIsChosen() {
        // The 4th of November 2026 is a Wednesday.
        final long now = moment(2026, 11, 4, 10, 0);
        final int mondayAndWednesday = ScheduleOccurrence.MONDAY | ScheduleOccurrence.WEDNESDAY;
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, 20 * 60,
                mondayAndWednesday, 0L, now, BERLIN);
        assertEquals(moment(2026, 11, 4, 20, 0), next);
    }

    @Test
    void aWeeklyScheduleSkipsTheDaysThatAreNotChosen() {
        // The 4th of November 2026 is a Wednesday, the 5th a Thursday and the
        // 6th a Friday.
        final long now = moment(2026, 11, 4, 21, 0);
        final int mondayAndWednesday = ScheduleOccurrence.MONDAY | ScheduleOccurrence.WEDNESDAY;
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, 20 * 60,
                mondayAndWednesday, 0L, now, BERLIN);
        assertEquals(moment(2026, 11, 9, 20, 0), next);
    }

    @Test
    void aWeeklyScheduleWithoutADayNeverFires() {
        final long now = moment(2026, 11, 4, 10, 0);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, 20 * 60,
                0, 0L, now, BERLIN);
        assertEquals(ScheduleOccurrence.NONE, next);
    }

    @Test
    void aScheduleThatHappensOnceFiresAtItsMoment() {
        final long now = moment(2026, 11, 4, 10, 0);
        final long once = moment(2026, 11, 7, 19, 30);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.ONE_TIME, 19 * 60 + 30,
                ScheduleOccurrence.EVERY_DAY, once, now, BERLIN);
        assertEquals(once, next);
    }

    @Test
    void aScheduleThatHappensOnceIsOverWhenItsMomentHasPassed() {
        final long now = moment(2026, 11, 8, 10, 0);
        final long once = moment(2026, 11, 7, 19, 30);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.ONE_TIME, 19 * 60 + 30,
                ScheduleOccurrence.EVERY_DAY, once, now, BERLIN);
        assertEquals(ScheduleOccurrence.NONE, next);
    }

    @Test
    void theTimeOfTheDayIsTheTimeOfTheWallClockOfTheUser() {
        // The 1st of November 2026 is the day of the change of the time in
        // Europe: the clock is put back an hour at three in the morning.
        final long beforeTheChange = moment(2026, 11, 1, 1, 30);
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 2 * 60 + 30,
                ScheduleOccurrence.EVERY_DAY, 0L, beforeTheChange, BERLIN);
        final Calendar calendar = Calendar.getInstance(BERLIN);
        calendar.setTimeInMillis(next);
        assertEquals(2, calendar.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, calendar.get(Calendar.MINUTE));
    }

    @Test
    void theTimeOfTheDayIsTheTimeOfTheWallClockInAnotherTimeZone() {
        final TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        final long now = moment(2026, 11, 4, 10, 0);
        // Half past eight in the morning in New York is half past two in the
        // afternoon in Berlin in November: the time of a schedule is the time
        // of the wall clock of the user, so it is entered as half past eight.
        final long next = ScheduleOccurrence.nextFireAt(ScheduleKind.DAILY, 8 * 60 + 30,
                ScheduleOccurrence.EVERY_DAY, 0L, now, newYork);
        final Calendar calendar = Calendar.getInstance(BERLIN);
        calendar.setTimeInMillis(next);
        assertEquals(14, calendar.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, calendar.get(Calendar.MINUTE));
    }

    @Test
    void everyDayOfTheWeekCanBeChosen() {
        for (int bit = 1; bit <= ScheduleOccurrence.SUNDAY; bit = bit << 1) {
            assertTrue(ScheduleOccurrence.MONDAY <= bit);
            final String name = ScheduleOccurrence.nameOfDay(bit);
            assertTrue(name.length() > 0, "the day " + bit + " has no name");
        }
    }
}
