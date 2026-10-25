package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The filter of the log screen.
 */
class LogQueryTest {

    private List<LogEntry> sample() {
        return new ArrayList<>(Arrays.asList(
                new LogEntry(1, LogLevel.VERBOSE, "ExoPlayerWrapper", "A verbose line"),
                new LogEntry(2, LogLevel.DEBUG, "ExoPlayerWrapper", "A debug line"),
                new LogEntry(3, LogLevel.INFO, "PlayerService", "The playback is paused"),
                new LogEntry(4, LogLevel.WARN, "NetworkMonitor", "The network is gone"),
                new LogEntry(5, LogLevel.ERROR, "PlayerService", "The stream failed")));
    }

    @Test
    void anEmptyFilterLetsEveryLineThrough() {
        List<LogEntry> result = LogQuery.all().apply(sample());

        assertEquals(5, result.size());
        assertTrue(LogQuery.all().isEmpty());
    }

    @Test
    void theFilterKeepsTheWantedLevelAndEverythingAboveIt() {
        List<LogEntry> result = LogQuery.all().withMinimumLevel(LogLevel.WARN).apply(sample());

        assertEquals(2, result.size());
        assertEquals(LogLevel.WARN, result.get(0).getLevel());
        assertEquals(LogLevel.ERROR, result.get(1).getLevel());
    }

    @Test
    void theFilterKeepsTheLinesOfTheWantedTag() {
        List<LogEntry> result = LogQuery.all().withTag("PlayerService").apply(sample());

        assertEquals(2, result.size());
        assertEquals("PlayerService", result.get(0).getTag());
    }

    @Test
    void theTagOfTheFilterIsNotCaseSensitive() {
        List<LogEntry> result = LogQuery.all().withTag("playerservice").apply(sample());

        assertEquals(2, result.size());
    }

    @Test
    void theFilterKeepsTheLinesThatMentionTheWantedText() {
        List<LogEntry> result = LogQuery.all().withText("paused").apply(sample());

        assertEquals(1, result.size());
        assertEquals("The playback is paused", result.get(0).getMessage());
    }

    @Test
    void theTextOfTheFilterIsNotCaseSensitive() {
        List<LogEntry> result = LogQuery.all().withText("PAUSED").apply(sample());

        assertEquals(1, result.size());
    }

    @Test
    void theTextOfTheFilterAlsoLooksAtTheTag() {
        List<LogEntry> result = LogQuery.all().withText("NetworkMonitor").apply(sample());

        assertEquals(1, result.size());
        assertEquals("The network is gone", result.get(0).getMessage());
    }

    @Test
    void thePartsOfTheFilterWorkTogether() {
        List<LogEntry> result = LogQuery.all()
                .withMinimumLevel(LogLevel.INFO)
                .withTag("PlayerService")
                .withText("failed")
                .apply(sample());

        assertEquals(1, result.size());
        assertEquals("The stream failed", result.get(0).getMessage());
    }

    @Test
    void aFilterThatNothingMatchesIsEmpty() {
        List<LogEntry> result = LogQuery.all()
                .withMinimumLevel(LogLevel.ERROR)
                .withTag("NetworkMonitor")
                .apply(sample());

        assertTrue(result.isEmpty());
    }

    @Test
    void aQueryWithoutEntriesDoesNotBreak() {
        List<LogEntry> result = LogQuery.all().apply(null);

        assertTrue(result.isEmpty());
    }

    @Test
    void aLineIsNeverMatchedWhenItIsMissing() {
        assertFalse(LogQuery.all().matches(null));
    }
}
