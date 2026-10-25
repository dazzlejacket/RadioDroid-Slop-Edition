package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The setting that says how much of the log is kept.
 */
class LogSettingTest {

    @Test
    void theSettingOffKeepsNothing() {
        assertFalse(LogSetting.isEnabledFor(LogSetting.OFF));
    }

    @Test
    void everyOtherSettingKeepsTheLog() {
        assertTrue(LogSetting.isEnabledFor(LogSetting.NORMAL));
        assertTrue(LogSetting.isEnabledFor(LogSetting.VERBOSE));
        assertTrue(LogSetting.isEnabledFor(LogSetting.ALL));
    }

    @Test
    void anUnknownSettingKeepsTheImportantLines() {
        assertTrue(LogSetting.isEnabledFor("something else"));
        assertEquals(LogLevel.INFO, LogSetting.levelFor("something else"));
        assertEquals(LogLevel.INFO, LogSetting.levelFor(null));
    }

    @Test
    void theSettingNormalKeepsTheImportantLines() {
        assertEquals(LogLevel.INFO, LogSetting.levelFor(LogSetting.NORMAL));
    }

    @Test
    void theSettingVerboseKeepsTheLinesOfTheDeveloper() {
        assertEquals(LogLevel.DEBUG, LogSetting.levelFor(LogSetting.VERBOSE));
    }

    @Test
    void theSettingAllKeepsEveryLine() {
        assertEquals(LogLevel.VERBOSE, LogSetting.levelFor(LogSetting.ALL));
    }

    @Test
    void theValueOfTheSettingIsFoundBack() {
        assertEquals(LogSetting.OFF, LogSetting.settingFor(LogLevel.INFO, false));
        assertEquals(LogSetting.NORMAL, LogSetting.settingFor(LogLevel.INFO, true));
        assertEquals(LogSetting.VERBOSE, LogSetting.settingFor(LogLevel.DEBUG, true));
        assertEquals(LogSetting.ALL, LogSetting.settingFor(LogLevel.VERBOSE, true));
    }

    @Test
    void aSettingWithoutALevelIsTheNormalOne() {
        assertEquals(LogSetting.NORMAL, LogSetting.settingFor(null, true));
    }
}
