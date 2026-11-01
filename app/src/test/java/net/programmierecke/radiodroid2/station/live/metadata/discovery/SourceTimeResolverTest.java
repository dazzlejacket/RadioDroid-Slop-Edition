package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The reading of the times that a source gives. The Ibero feed writes its
 * times in more than one way, so the reading has to work without knowing the
 * way in advance.
 */
class SourceTimeResolverTest {

    private static long epoch(int year, int month, int day, int hour, int minute, int second) {
        java.util.Calendar calendar = new java.util.GregorianCalendar(
                java.util.TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, second);
        return calendar.getTimeInMillis();
    }

    @Test void aTimeWithItsOwnZoneIsReadAsItIs() {
        long observed = epoch(2026, 11, 1, 3, 15, 0);
        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("2026-10-31T21:15:04-06:00", observed);
        assertTrue(resolved.isResolved());
        assertEquals(epoch(2026, 11, 1, 3, 15, 4), resolved.epochMillis);
    }

    @Test void theDayBeforeTheMonthIsFoundByTheMomentOfTheObservation() {
        // The Ibero feed writes "11/01/2026 02:52:21" for the first of
        // November, in the time of Greenwich.
        long observed = epoch(2026, 11, 1, 2, 54, 0);
        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("11/01/2026 02:52:21", observed);
        assertTrue(resolved.isResolved());
        assertEquals(epoch(2026, 11, 1, 2, 52, 21), resolved.epochMillis);
    }

    @Test void theMonthBeforeTheDayIsFoundByTheMomentOfTheObservation() {
        // The same feed writes "10/31/2026 22:55:55" for the last of
        // October, in the time of the server, which is four hours behind.
        long observed = epoch(2026, 11, 1, 3, 12, 0);
        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("10/31/2026 22:55:55", observed);
        assertTrue(resolved.isResolved());
        assertEquals(epoch(2026, 11, 1, 2, 55, 55), resolved.epochMillis);
    }

    @Test void aListOfTimesIsReadFromTheNewestToTheOldest() {
        // A list of a station that changes the way it writes its times.
        long observed = epoch(2026, 11, 1, 3, 15, 0);
        List<String> raws = Arrays.asList(
                "11/01/2026 02:58:56",
                "11/01/2026 02:56:24",
                "11/01/2026 02:52:21",
                "10/31/2026 22:55:55",
                "10/31/2026 20:10:20");
        long[] times = SourceTimeResolver.resolveSequence(raws, observed);
        assertEquals(5, times.length);
        for (int i = 1; i < times.length; i++) {
            assertTrue(times[i] < times[i - 1],
                    "the list must go from the newest song to the oldest one: " + times[i] + " " + times[i - 1]);
        }
        assertEquals(epoch(2026, 11, 1, 2, 58, 56), times[0]);
        // The zone of the newest song is kept for the whole list, so that the
        // distances between the songs stay right when the source changes the
        // way it writes its dates.
        assertEquals(epoch(2026, 10, 31, 22, 55, 55), times[3]);
    }

    @Test void aReadingInTheFutureLosesAgainstAReadingInThePast() {
        // The Ibero feed writes the newest song of the station as
        // "11/01/2026 04:05:05", in the time of Greenwich. Read in the time
        // of Greenwich it is 48 minutes old. Read in a zone one hour behind
        // Greenwich it would lie more than ten minutes in the future, and a
        // song cannot have started after the moment in which it was seen.
        long observed = epoch(2026, 11, 1, 4, 54, 31);
        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("11/01/2026 04:05:05", observed);

        assertTrue(resolved.isResolved());
        assertEquals(epoch(2026, 11, 1, 4, 5, 5), resolved.epochMillis);
        assertTrue(resolved.epochMillis <= observed,
                "a song cannot have started in the future of the observation");
    }

    @Test void aTimeOfWhichEveryReadingLiesInTheFutureIsStillRead() {
        // When no reading lies in the past, the closest one is used, and it
        // is not one of the readings of the wrong month, which lies months
        // away.
        long observed = epoch(2026, 11, 1, 0, 0, 0);
        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("11/01/2026 15:05:05", observed);

        assertTrue(resolved.isResolved());
        assertEquals(epoch(2026, 11, 1, 1, 5, 5), resolved.epochMillis);
    }

    @Test void aTimeWithoutAUsableShapeIsNotGuessed() {
        assertFalse(SourceTimeResolver.resolve("", 1000L).isResolved());
        assertFalse(SourceTimeResolver.resolve("not a time", 1000L).isResolved());
        assertFalse(SourceTimeResolver.resolve("00:00:00", 1000L).isResolved());
    }

    @Test void aTimeThatIsOnlyANumberIsAStampOfTheEpoch() {
        SourceTimeResolver.Resolved seconds = SourceTimeResolver.resolve("1793501782", 1793501782000L);
        assertEquals(1793501782000L, seconds.epochMillis);
        SourceTimeResolver.Resolved millis = SourceTimeResolver.resolve("1793501782000", 1793501782000L);
        assertEquals(1793501782000L, millis.epochMillis);
    }

    @Test void aTimeOfTheDayIsReadAgainstTheDayOfTheObservation() {
        java.util.Calendar calendar = new java.util.GregorianCalendar();
        calendar.clear();
        calendar.set(2026, 10, 1, 20, 47, 0);
        long observed = calendar.getTimeInMillis();

        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("20:46:38", observed);

        assertTrue(resolved.isResolved());
        java.util.Calendar expected = new java.util.GregorianCalendar();
        expected.clear();
        expected.set(2026, 10, 1, 20, 46, 38);
        assertEquals(expected.getTimeInMillis(), resolved.epochMillis);
    }

    @Test void aNoteBehindTheTimeOfTheDayIsNotAPartOfIt() {
        java.util.Calendar calendar = new java.util.GregorianCalendar();
        calendar.clear();
        calendar.set(2026, 10, 1, 20, 47, 0);
        long observed = calendar.getTimeInMillis();

        SourceTimeResolver.Resolved resolved = SourceTimeResolver.resolve("20:46:38 (Now)", observed);

        assertTrue(resolved.isResolved());
        java.util.Calendar expected = new java.util.GregorianCalendar();
        expected.clear();
        expected.set(2026, 10, 1, 20, 46, 38);
        assertEquals(expected.getTimeInMillis(), resolved.epochMillis);
    }
}
