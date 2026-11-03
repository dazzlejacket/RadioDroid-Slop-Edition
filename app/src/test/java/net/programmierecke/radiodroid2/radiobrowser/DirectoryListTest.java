package net.programmierecke.radiodroid2.radiobrowser;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Checks the rule of the copy of the directory of the radio browser: an
 * empty answer must not throw the saved list away.
 */
public class DirectoryListTest {

    @Test
    public void anAnswerWithStationsReplacesTheSavedList() {
        assertTrue(DirectoryList.replacesTheSavedList(1));
        assertTrue(DirectoryList.replacesTheSavedList(2500));
    }

    @Test
    public void anEmptyAnswerKeepsTheSavedList() {
        assertFalse(DirectoryList.replacesTheSavedList(0));
    }
}
