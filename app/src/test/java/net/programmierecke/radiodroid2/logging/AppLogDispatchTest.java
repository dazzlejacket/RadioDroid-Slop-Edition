package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The dispatch of the logger: every level and every overload has to reach the
 * sink exactly once, and the logger must never call itself.
 */
class AppLogDispatchTest {

    /** A line that the sink saw. */
    private static final class Line {
        final LogLevel level;
        final String tag;
        final String message;
        final Throwable error;

        Line(LogLevel level, String tag, String message, Throwable error) {
            this.level = level;
            this.tag = tag;
            this.message = message;
            this.error = error;
        }
    }

    /** A sink that keeps every line it sees. */
    private static final class RecordingSink implements LogSink {
        final List<Line> lines = new ArrayList<>();

        @Override
        public void write(LogLevel level, String tag, String message, Throwable error) {
            lines.add(new Line(level, tag, message, error));
        }
    }

    private RecordingSink sink;

    @BeforeEach
    void prepare() {
        sink = new RecordingSink();
        AppLog.setSink(sink);
        AppLog.applySetting(LogSetting.ALL);
        AppLog.clear();
    }

    @AfterEach
    void restore() {
        AppLog.setSink(null);
        AppLog.applySetting(LogSetting.NORMAL);
        AppLog.clear();
    }

    @Test
    void everyLevelReachesTheSinkWithItsOwnLevel() {
        AppLog.v("TAG", "verbose");
        AppLog.d("TAG", "debug");
        AppLog.i("TAG", "info");
        AppLog.w("TAG", "warn");
        AppLog.e("TAG", "error");

        assertEquals(5, sink.lines.size());
        assertEquals(LogLevel.VERBOSE, sink.lines.get(0).level);
        assertEquals(LogLevel.DEBUG, sink.lines.get(1).level);
        assertEquals(LogLevel.INFO, sink.lines.get(2).level);
        assertEquals(LogLevel.WARN, sink.lines.get(3).level);
        assertEquals(LogLevel.ERROR, sink.lines.get(4).level);
    }

    @Test
    void everyLevelWithAnErrorReachesTheSinkWithItsOwnLevel() {
        RuntimeException error = new RuntimeException("boom");

        AppLog.v("TAG", "verbose", error);
        AppLog.d("TAG", "debug", error);
        AppLog.i("TAG", "info", error);
        AppLog.w("TAG", "warn", error);
        AppLog.e("TAG", "error", error);

        assertEquals(5, sink.lines.size());
        assertEquals(LogLevel.VERBOSE, sink.lines.get(0).level);
        assertEquals(LogLevel.DEBUG, sink.lines.get(1).level);
        assertEquals(LogLevel.INFO, sink.lines.get(2).level);
        assertEquals(LogLevel.WARN, sink.lines.get(3).level);
        assertEquals(LogLevel.ERROR, sink.lines.get(4).level);
        for (Line line : sink.lines) {
            assertSame(error, line.error, "the error has to reach the sink unchanged");
        }
    }

    @Test
    void theTagAndTheTextReachTheSink() {
        AppLog.i("MyTag", "My message");

        assertEquals(1, sink.lines.size());
        assertEquals("MyTag", sink.lines.get(0).tag);
        assertEquals("My message", sink.lines.get(0).message);
    }

    @Test
    void everyLevelIsKeptInTheLogOfTheApp() {
        AppLog.v("TAG", "verbose");
        AppLog.d("TAG", "debug");
        AppLog.i("TAG", "info");
        AppLog.w("TAG", "warn");
        AppLog.e("TAG", "error");

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(5, entries.size());
        assertEquals(LogLevel.VERBOSE, entries.get(0).getLevel());
        assertEquals(LogLevel.DEBUG, entries.get(1).getLevel());
        assertEquals(LogLevel.INFO, entries.get(2).getLevel());
        assertEquals(LogLevel.WARN, entries.get(3).getLevel());
        assertEquals(LogLevel.ERROR, entries.get(4).getLevel());
    }

    @Test
    void anErrorIsKeptWithItsStackTrace() {
        AppLog.e("TAG", "it broke", new IllegalStateException("the reason"));

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        LogEntry entry = entries.get(0);
        assertEquals(LogLevel.ERROR, entry.getLevel());
        assertEquals("it broke", entry.getMessage());
        assertNotNull(entry.getStackTrace());
        assertTrue(entry.getStackTrace().contains("IllegalStateException"),
                "the stack trace has to name the error: " + entry.getStackTrace());
        assertTrue(entry.getStackTrace().contains("the reason"),
                "the stack trace has to carry the message of the error: " + entry.getStackTrace());
    }

    @Test
    void aLineWithoutATextIsKeptAsNull() {
        AppLog.i("TAG", null);

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        assertEquals("null", entries.get(0).getMessage());
    }

    @Test
    void theLogOfTheAppIsEmptyWhenTheLogIsSwitchedOff() {
        AppLog.applySetting(LogSetting.OFF);

        AppLog.i("TAG", "info");
        AppLog.e("TAG", "error");

        assertTrue(AppLog.getEntries().isEmpty());
        assertEquals(2, sink.lines.size(), "logcat gets every line, also when the log is off");
    }

    @Test
    void theLogOfTheAppKeepsTheLinesFromTheLevelOn() {
        // The setting "verbose" keeps the lines of the developer and the
        // important ones. Only the setting "all" keeps the verbose lines.
        AppLog.applySetting(LogSetting.VERBOSE);

        AppLog.v("TAG", "verbose");
        AppLog.d("TAG", "debug");
        AppLog.i("TAG", "info");

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(2, entries.size());
        assertEquals(LogLevel.DEBUG, entries.get(0).getLevel());
        assertEquals(LogLevel.INFO, entries.get(1).getLevel());
    }

    @Test
    void aSinkThatThrowsDoesNotBreakTheLogger() {
        AppLog.setSink(new LogSink() {
            @Override
            public void write(LogLevel level, String tag, String message, Throwable error) {
                throw new IllegalStateException("the sink is broken");
            }
        });
        int failuresBefore = AppLog.getSinkFailureCount();

        AppLog.i("TAG", "the line survives");

        assertEquals(failuresBefore + 1, AppLog.getSinkFailureCount(),
                "the failure of the sink has to be counted");
        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        assertEquals("the line survives", entries.get(0).getMessage());
    }

    @Test
    void theStackTraceOfAnErrorIsTheSameAsTheOneOfAndroid() {
        RuntimeException error = new RuntimeException("boom");

        String text = AppLog.getStackTraceString(error);

        assertNotNull(text);
        assertTrue(text.contains("RuntimeException"));
        assertTrue(text.contains("boom"));
        assertEquals("", AppLog.getStackTraceString(null));
    }

    @Test
    void theLoggerAnswersWhetherALineIsWanted() {
        // The answer comes from logcat, so it is false in a unit test. What
        // matters here is that the answer is given and that the logger does
        // not call itself while it answers.
        assertFalse(AppLog.isLoggable("TAG", LogLevel.INFO.getPriority()));
    }
}
