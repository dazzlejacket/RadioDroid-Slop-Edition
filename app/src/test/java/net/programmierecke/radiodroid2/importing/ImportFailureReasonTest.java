package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The reason why a station could not be imported.
 *
 * <p>The reason is shown to the user, so it must not carry the account of the
 * user or the address of a stream with a password in it.</p>
 */
class ImportFailureReasonTest {

    @Test
    void theReasonNamesTheKindOfTheError() {
        String reason = ImportFailureReason.of(new IllegalStateException("the row is gone"));

        assertTrue(reason.startsWith("IllegalStateException"));
        assertTrue(reason.contains("the row is gone"));
    }

    @Test
    void anErrorWithoutAMessageIsNamedByItsKind() {
        assertEquals("IllegalStateException",
                ImportFailureReason.of(new IllegalStateException()));
    }

    @Test
    void thereIsNoReasonWithoutAnError() {
        assertEquals("", ImportFailureReason.of(null));
        assertEquals("", ImportFailureReason.ofTypeOnly(null));
    }

    @Test
    void theKindOfTheErrorCanBeShownWithoutItsMessage() {
        assertEquals("IllegalStateException",
                ImportFailureReason.ofTypeOnly(new IllegalStateException("a secret")));
    }

    @Test
    void thePasswordOfAnAccountIsNotInTheReason() {
        String message = "the stream http://user:hunter2@example.com/live/1.ts is broken";

        String reason = ImportFailureReason.of(new IllegalStateException(message));

        assertFalse(reason.contains("hunter2"));
        assertFalse(reason.contains("user"));
    }

    @Test
    void aLongReasonIsCutOff() {
        StringBuilder message = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            message.append('x');
        }

        String reason = ImportFailureReason.of(new IllegalStateException(message.toString()));

        assertTrue(reason.length() < 220);
        assertTrue(reason.endsWith("..."));
    }
}
