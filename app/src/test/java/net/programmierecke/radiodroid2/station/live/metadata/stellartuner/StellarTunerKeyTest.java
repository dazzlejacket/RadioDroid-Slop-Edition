package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.logging.LogRedactor;

import org.junit.jupiter.api.Test;

/**
 * The key of the user is a credential, so it never stands in the log.
 */
class StellarTunerKeyTest {

    /** A key of the shape that the service gives. */
    private static final String KEY = "aBcD1234efGh5678iJkL9012mNoP3456";

    @Test
    void theKeyNeverStandsInTheLog() {
        String line = "GET https://api.stellartunerlog.com/v1/nowplaying -> 200, X-API-Key: " + KEY;

        String redacted = LogRedactor.redact(line);

        assertFalse(redacted.contains(KEY), "the key of the user stands in the log");
    }

    @Test
    void theAddressOfTheServiceStandsInTheLog() {
        // The log has to show which service was talked to, so that a problem
        // can be found.
        String line = "GET https://api.stellartunerlog.com/v1/nowplaying -> 200, X-API-Key: " + KEY;

        String redacted = LogRedactor.redact(line);

        assertTrue(redacted.contains("stellartunerlog.com"),
                "the address of the service does not stand in the log");
    }

    @Test
    void aKeyThatStandsAloneIsTakenOutOfTheLog() {
        String redacted = LogRedactor.redact("the key is " + KEY + " and it is secret");

        assertFalse(redacted.contains(KEY), "the key of the user stands in the log");
    }
}
