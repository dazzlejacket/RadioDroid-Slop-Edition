package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The lines of the log that reach the file, the screen of the app and the
 * text that is shared must not carry a secret.
 */
class AppLogRedactionTest {

    @BeforeEach
    void prepare() {
        AppLog.setSink(null);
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
    void theLineOfTheLogHasNoSecret() {
        AppLog.i("Import", "the url is http://user:secret@host/path");

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        String message = entries.get(0).getMessage();
        assertFalse(message.contains("secret"), message);
        assertFalse(message.contains("user"), message);
        assertTrue(message.contains("host"), message);
    }

    @Test
    void theErrorOfTheLineHasNoSecret() {
        AppLog.e("Import", "it broke", new IllegalStateException("failed at http://user:secret@host"));

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        LogEntry entry = entries.get(0);
        assertFalse(entry.getMessage().contains("secret"), entry.getMessage());
        assertNotNullText(entry.getStackTrace());
        assertFalse(entry.getStackTrace().contains("secret"), entry.getStackTrace());
    }

    @Test
    void theTextThatIsSharedHasNoSecret() {
        AppLog.i("Import", "the url is http://user:secret@host/path");
        AppLog.w("Import", "the key is api_key=abc123");

        String text = AppLog.exportAsText(AppLog.getEntries());

        assertFalse(text.contains("secret"), text);
        assertFalse(text.contains("abc123"), text);
        assertTrue(text.contains("RadioDroid log"), text);
    }

    @Test
    void theImportantLinesAreKept() {
        // The log file keeps the important lines, also when the build of the
        // app is not the one of the developer.
        AppLog.applySetting(LogSetting.NORMAL);

        AppLog.d("Import", "a line of the developer");
        AppLog.w("Import", "a line that matters");

        List<LogEntry> entries = AppLog.getEntries();
        assertEquals(1, entries.size());
        assertEquals(LogLevel.WARN, entries.get(0).getLevel());
        assertEquals("a line that matters", entries.get(0).getMessage());
    }

    private static void assertNotNullText(String text) {
        assertTrue(text != null && !text.isEmpty(), "the error of the line has to be there");
    }
}
