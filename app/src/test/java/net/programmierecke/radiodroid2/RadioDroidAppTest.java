package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Checks the name that the app tells the servers of the internet.
 */
public class RadioDroidAppTest {

    @Test
    void theNameOfTheAppIsTheNameThatTheAppHas() {
        String userAgent = RadioDroidApp.userAgent();

        assertTrue(userAgent.startsWith("RadioDroid/"),
                "the app has to name itself with its own name: " + userAgent);
    }

    @Test
    void theNameDoesNotCarryTheOldNumber() {
        // Some servers of streams keep a list of the clients they do not
        // serve, and the name of the older RadioDroid is on that list. The
        // server of SomaFM closed the connection of every question of the
        // app, so that a station of the internet could not be added at all.
        String userAgent = RadioDroidApp.userAgent();

        assertFalse(userAgent.contains("RadioDroid2"),
                "the name in the header must not be the refused one: " + userAgent);
    }
}
