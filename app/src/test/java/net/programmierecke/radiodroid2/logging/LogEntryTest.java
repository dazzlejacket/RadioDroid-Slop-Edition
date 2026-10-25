package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * One line of the log and the level of a line.
 */
class LogEntryTest {

    @Test
    void theLineShowsTheTimeTheLevelAndTheTag() {
        LogEntry entry = new LogEntry(0, LogLevel.WARN, "NetworkMonitor", "The network is gone");

        String line = entry.format();

        assertTrue(line.contains("W/NetworkMonitor"), line);
        assertTrue(line.contains("The network is gone"), line);
    }

    @Test
    void theLineOfTheFileAlsoCarriesTheDate() {
        LogEntry entry = new LogEntry(0, LogLevel.INFO, "Tag", "Message");

        String line = entry.formatForFile();

        assertTrue(line.contains("I/Tag"), line);
        assertTrue(line.contains("Message"), line);
        // The date comes before the time, so it is longer than the short one.
        assertTrue(line.length() > entry.format().length(), line);
    }

    @Test
    void aStackTraceIsWrittenUnderTheLine() {
        LogEntry entry = new LogEntry(0, LogLevel.ERROR, "Tag", "It broke", "at line 42");

        assertTrue(entry.format().contains("at line 42"), entry.format());
        assertEquals("at line 42", entry.getStackTrace());
    }

    @Test
    void aLineWithoutAStackTraceHasNone() {
        LogEntry entry = new LogEntry(0, LogLevel.INFO, "Tag", "Message");

        assertNull(entry.getStackTrace());
        assertFalse(entry.format().contains("\n"));
    }

    @Test
    void aLineWithoutATagOrAMessageIsStillUsable() {
        LogEntry entry = new LogEntry(0, null, null, null);

        assertEquals("", entry.getTag());
        assertEquals("", entry.getMessage());
        assertEquals(LogLevel.INFO, entry.getLevel());
    }

    @Test
    void theLevelsKnowTheirPriority() {
        assertEquals(2, LogLevel.VERBOSE.getPriority());
        assertEquals(3, LogLevel.DEBUG.getPriority());
        assertEquals(4, LogLevel.INFO.getPriority());
        assertEquals(5, LogLevel.WARN.getPriority());
        assertEquals(6, LogLevel.ERROR.getPriority());
    }

    @Test
    void aPriorityOfLogcatBelongsToALevel() {
        assertEquals(LogLevel.WARN, LogLevel.fromPriority(5));
        assertEquals(LogLevel.ERROR, LogLevel.fromPriority(6));
    }

    @Test
    void anUnknownPriorityFallsBackToInfo() {
        assertEquals(LogLevel.INFO, LogLevel.fromPriority(99));
    }

    @Test
    void aLevelIsImportantEnoughWhenItIsNotBelowTheMinimum() {
        assertTrue(LogLevel.ERROR.isAtLeast(LogLevel.WARN));
        assertTrue(LogLevel.WARN.isAtLeast(LogLevel.WARN));
        assertFalse(LogLevel.INFO.isAtLeast(LogLevel.WARN));
        assertTrue(LogLevel.VERBOSE.isAtLeast(null));
    }

    @Test
    void theLevelsHaveTheirLetter() {
        assertEquals('V', LogLevel.VERBOSE.getLetter());
        assertEquals('D', LogLevel.DEBUG.getLetter());
        assertEquals('I', LogLevel.INFO.getLetter());
        assertEquals('W', LogLevel.WARN.getLetter());
        assertEquals('E', LogLevel.ERROR.getLetter());
    }
}
