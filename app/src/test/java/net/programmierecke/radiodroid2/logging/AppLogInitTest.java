package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.content.ContextWrapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The preparation of the log at the start of the app.
 */
class AppLogInitTest {

    @BeforeEach
    void prepare() {
        AppLog.applySetting(LogSetting.NORMAL);
        AppLog.clear();
    }

    @AfterEach
    void restore() {
        AppLog.applySetting(LogSetting.NORMAL);
        AppLog.clear();
    }

    @Test
    void theLogIsPreparedWithoutAContext() {
        AppLog.init(null);

        assertEquals(LogSetting.NORMAL, AppLog.getSetting());
    }

    @Test
    void theLogIsPreparedAtTheStartOfTheApp() {
        AppLog.init(new ContextWrapper(null));

        assertEquals(LogSetting.NORMAL, AppLog.getSetting());
        assertTrue(AppLog.isCaptureEnabled());
        assertEquals(LogLevel.INFO, AppLog.getMinimumLevel());
    }

    @Test
    void theLogCanBePreparedTwice() {
        AppLog.init(new ContextWrapper(null));
        AppLog.init(new ContextWrapper(null));

        assertEquals(LogSetting.NORMAL, AppLog.getSetting());
    }

    @Test
    void aLineCanBeWrittenBeforeTheLogIsPrepared() {
        AppLog.i("TAG", "the line before the start");

        assertEquals(1, AppLog.getEntries().size());
        assertEquals("the line before the start", AppLog.getEntries().get(0).getMessage());
    }

    @Test
    void theSettingOfTheLogIsTakenOver() {
        AppLog.applySetting(LogSetting.ALL);

        assertEquals(LogSetting.ALL, AppLog.getSetting());
        assertEquals(LogLevel.VERBOSE, AppLog.getMinimumLevel());
        assertTrue(AppLog.isCaptureEnabled());
    }

    @Test
    void theLowestLevelCanBeSetDirectly() {
        AppLog.setMinimumLevel(LogLevel.WARN);

        assertEquals(LogLevel.WARN, AppLog.getMinimumLevel());
        assertTrue(AppLog.isCaptureEnabled());

        AppLog.setMinimumLevel(null);

        assertEquals(LogLevel.INFO, AppLog.getMinimumLevel(),
                "without a level the important lines are kept");
    }

    @Test
    void clearingRemovesEveryLine() {
        AppLog.i("TAG", "one");
        AppLog.i("TAG", "two");

        AppLog.clear();

        assertTrue(AppLog.getEntries().isEmpty());
    }

    @Test
    void theLogOfTheAppCanBeReadAsText() {
        AppLog.i("TAG", "one");
        AppLog.e("TAG", "two", new RuntimeException("boom"));

        String text = AppLog.exportAsText(AppLog.getEntries());

        assertNotNull(text);
        assertTrue(text.contains("RadioDroid log"));
        assertTrue(text.contains("one"));
        assertTrue(text.contains("two"));
        assertTrue(text.contains("RuntimeException"));
    }

    @Test
    void withoutAFileThereIsNoLogFile() {
        // A unit test has no cache directory, so the log file cannot be made.
        assertNull(AppLog.getLogFile());
    }
}
