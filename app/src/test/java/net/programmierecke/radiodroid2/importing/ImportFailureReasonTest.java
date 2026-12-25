package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** The import list must explain failures without exposing implementation diagnostics. */
class ImportFailureReasonTest {

    @Test
    void theReasonDoesNotNameTheExceptionClass() {
        String reason = ImportFailureReason.of(new IllegalStateException("the row is gone"));

        assertEquals("This station could not be imported.", reason);
        assertFalse(reason.contains("IllegalStateException"));
    }

    @Test
    void networkFailuresAreExplainedForListeners() {
        assertEquals("The server took too long to answer.",
                ImportFailureReason.of(new java.net.SocketTimeoutException("timeout after 10 seconds")));
        assertEquals("The server could not be reached.",
                ImportFailureReason.of(new java.net.UnknownHostException("stream.example")));
    }

    @Test
    void unsupportedEntriesAreExplainedWithoutParserDetails() {
        assertEquals("This station entry is not supported.",
                ImportFailureReason.of(new IllegalArgumentException("malformed json at column 8")));
    }

    @Test
    void thereIsNoReasonWithoutAnError() {
        assertEquals("", ImportFailureReason.of(null));
        assertEquals("", ImportFailureReason.ofTypeOnly(null));
    }

    @Test
    void typeOnlyIsGeneric() {
        assertEquals("This station could not be imported.",
                ImportFailureReason.ofTypeOnly(new IllegalStateException("a secret")));
    }

    @Test
    void noSecretOrRawAddressIsInTheReason() {
        String message = "the stream http://user:hunter2@example.com/live/1.ts is broken";

        String reason = ImportFailureReason.of(new IllegalStateException(message));

        assertFalse(reason.contains("hunter2"));
        assertFalse(reason.contains("example.com"));
        assertFalse(reason.contains("IllegalStateException"));
    }
}
