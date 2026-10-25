package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The progress of a running recording.
 */
class RecordingProgressTest {

    @Test
    void aRecordingThatJustStartedHasNoTime() {
        assertEquals("00:00", RecordingProgress.formatDuration(0L));
    }

    @Test
    void aNegativeTimeIsTreatedAsNoTime() {
        assertEquals("00:00", RecordingProgress.formatDuration(-5000L));
    }

    @Test
    void aTimeBelowAMinuteIsWrittenWithSeconds() {
        assertEquals("00:42", RecordingProgress.formatDuration(42_000L));
    }

    @Test
    void aTimeBelowAMinuteThatIsNotWholeIsRoundedDown() {
        assertEquals("00:42", RecordingProgress.formatDuration(42_999L));
    }

    @Test
    void aTimeAboveAMinuteIsWrittenWithMinutes() {
        assertEquals("01:02", RecordingProgress.formatDuration(62_000L));
    }

    @Test
    void aTimeAboveAnHourIsWrittenWithHours() {
        assertEquals("1:02:03", RecordingProgress.formatDuration(3_723_000L));
    }

    @Test
    void aTimeOfMoreThanAnHourKeepsTheHours() {
        assertEquals("25:00:00", RecordingProgress.formatDuration(90_000_000L));
    }
}
