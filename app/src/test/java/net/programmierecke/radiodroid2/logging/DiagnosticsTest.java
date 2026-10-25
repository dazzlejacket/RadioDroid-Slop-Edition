package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The line of the diagnostics: one line, sorted keys, redacted values.
 */
class DiagnosticsTest {

    /** A sink that keeps every line it sees. */
    private static final class RecordingSink implements LogSink {
        final List<String> messages = new ArrayList<>();

        @Override
        public void write(LogLevel level, String tag, String message, Throwable error) {
            messages.add(message);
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
    void theLineStartsWithTheNameOfTheEvent() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("parsed", 177);
        values.put("selected", 177);
        values.put("added", 0);

        String line = Diagnostics.format("import", values);

        assertTrue(line.startsWith("DIAG what=import"), line);
        assertTrue(line.contains("parsed=177"), line);
        assertTrue(line.contains("selected=177"), line);
        assertTrue(line.contains("added=0"), line);
    }

    @Test
    void theKeysAreSorted() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("selected", 177);
        values.put("parsed", 177);
        values.put("added", 0);

        String line = Diagnostics.format("import", values);

        assertEquals("DIAG what=import added=0 parsed=177 selected=177", line);
    }

    @Test
    void theValuesAreRedacted() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("url", "http://user:secret@host/path");
        values.put("key", "api_key=abc123");

        String line = Diagnostics.format("import", values);

        assertFalse(line.contains("secret"), line);
        assertFalse(line.contains("abc123"), line);
    }

    @Test
    void theLineHasNoLineBreak() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("error", "the first line\nthe second line\r\nthe third line");

        String line = Diagnostics.format("import", values);

        assertFalse(line.contains("\n"), line);
        assertFalse(line.contains("\r"), line);
    }

    @Test
    void theLineHasNoTextWithoutValues() {
        assertEquals("DIAG what=import", Diagnostics.format("import", null));
        assertEquals("DIAG what=import", Diagnostics.format("import", new LinkedHashMap<String, Object>()));
    }

    @Test
    void theSummaryWritesOneLineIntoTheLog() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("parsed", 177);
        values.put("added", 0);

        Diagnostics.summary("Import", "import", values);

        assertEquals(1, sink.messages.size());
        assertEquals("DIAG what=import added=0 parsed=177", sink.messages.get(0));
    }

    @Test
    void theSummaryIsAlsoInTheLogOfTheApp() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("parsed", 177);

        Diagnostics.summary("Import", "import", values);

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        assertEquals("DIAG what=import parsed=177", entries.get(0).getMessage());
    }
}
