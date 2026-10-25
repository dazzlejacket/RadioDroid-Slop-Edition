package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that take the secrets out of the lines of the log.
 */
class LogRedactorTest {

    @Test
    void aUrlWithAnAccountLosesTheNameAndThePassword() {
        String redacted = LogRedactor.redact("http://user:secret@host/path");

        assertFalse(redacted.contains("secret"), redacted);
        assertFalse(redacted.contains("user"), redacted);
        assertTrue(redacted.contains("host"), redacted);
    }

    @Test
    void aStreamUrlLosesThePathAndTheTokenButKeepsTheHost() {
        String redacted = LogRedactor.redact(
                "http://radio.example.com:8000/stream/12345?token=ABCDEF0123456789ABCDEF0123456789");

        assertTrue(redacted.contains("radio.example.com"), redacted);
        assertFalse(redacted.contains("ABCDEF0123456789"), redacted);
        assertFalse(redacted.contains("/stream"), redacted);
        assertFalse(redacted.contains("token="), redacted);
    }

    @Test
    void anXtreamUrlLosesTheNameOfTheAccountAndThePassword() {
        String redacted = LogRedactor.redact(
                "http://panel.example.com:8080/live/alice/s3cret/42.ts?username=alice&password=s3cret");

        assertTrue(redacted.contains("panel.example.com"), redacted);
        assertFalse(redacted.contains("alice"), redacted);
        assertFalse(redacted.contains("s3cret"), redacted);
    }

    @Test
    void anApiKeyInAQueryStringIsGoneButTheRestIsKept() {
        String redacted = LogRedactor.redact("api_key=abc123&x=1");

        assertFalse(redacted.contains("abc123"), redacted);
        assertTrue(redacted.contains("x=1"), redacted);
        assertTrue(redacted.contains("api_key"), redacted);
    }

    @Test
    void aPasswordInAJsonTextIsGone() {
        String redacted = LogRedactor.redact("{\"password\": \"hunter2\"}");

        assertFalse(redacted.contains("hunter2"), redacted);
        assertTrue(redacted.contains("password"), redacted);
    }

    @Test
    void aPasswordInAPairIsGone() {
        assertFalse(LogRedactor.redact("password=hunter2").contains("hunter2"));
        assertFalse(LogRedactor.redact("password: hunter2").contains("hunter2"));
        assertFalse(LogRedactor.redact("token=abc123").contains("abc123"));
        assertFalse(LogRedactor.redact("auth=abc123").contains("abc123"));
        assertFalse(LogRedactor.redact("signature=abc123").contains("abc123"));
        assertFalse(LogRedactor.redact("user=alice").contains("alice"));
    }

    @Test
    void anEmailAddressIsGone() {
        String redacted = LogRedactor.redact("the account john.doe@example.com was used");

        assertFalse(redacted.contains("john.doe"), redacted);
        assertFalse(redacted.contains("example.com"), redacted);
    }

    @Test
    void anAddressOfAPrivateNetworkIsGone() {
        assertFalse(LogRedactor.redact("cannot reach 192.168.178.42:8000").contains("192.168.178.42"));
        assertFalse(LogRedactor.redact("cannot reach 10.0.0.7").contains("10.0.0.7"));
        assertFalse(LogRedactor.redact("cannot reach 127.0.0.1").contains("127.0.0.1"));
    }

    @Test
    void aLongOpaqueTokenIsGone() {
        String redacted = LogRedactor.redact("the id is a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6");

        assertFalse(redacted.contains("a1b2c3d4e5f6"), redacted);
    }

    @Test
    void anOrdinarySentenceIsNotChanged() {
        String text = "The station list was refreshed and 177 stations are shown in the list.";

        assertEquals(text, LogRedactor.redact(text));
    }

    @Test
    void aWordThatOnlyLooksLikeASecretIsNotChanged() {
        // The name of the rule needs a whole word, so a word that ends with
        // it stays readable.
        assertEquals("monkey=1", LogRedactor.redact("monkey=1"));
        assertEquals("the key of the station is 42", LogRedactor.redact("the key of the station is 42"));
        assertEquals("ExoPlayerWrapper: the player is ready",
                LogRedactor.redact("ExoPlayerWrapper: the player is ready"));
    }

    @Test
    void anAddressWithoutAPathStaysReadable() {
        // There is nothing to take out of it, so the host stays as it is.
        assertEquals("see http://radio.example.com for the list",
                LogRedactor.redact("see http://radio.example.com for the list"));
    }

    @Test
    void aUuidIsNotChanged() {
        // The identifier of a station has to stay readable.
        String text = "station 550e8400-e29b-41d4-a716-446655440000 was added";

        assertEquals(text, LogRedactor.redact(text));
    }

    @Test
    void theTagOfTheLineIsNotChanged() {
        String tag = "0123456789abcdef0123456789";
        String text = "the line of " + tag;

        assertEquals(text, LogRedactor.redact(text, tag));
        assertEquals("StreamProxy", LogRedactor.redactTag("StreamProxy"));
    }

    @Test
    void anAlreadyRedactedTextIsNotChanged() {
        String text = "http://host/<redacted> api_key=<redacted> mail <redacted>";

        assertEquals(text, LogRedactor.redact(text));
    }

    @Test
    void nothingAndNoTextDoNotThrow() {
        assertEquals("", LogRedactor.redact(null));
        assertEquals("", LogRedactor.redact(""));
        assertEquals("", LogRedactor.redact(null, null));
        assertEquals("", LogRedactor.redactTag(null));
        assertEquals("", LogRedactor.redactTag(""));
    }

    @Test
    void theMarkerIsUsedForEverySecret() {
        assertTrue(LogRedactor.redact("http://user:secret@host/path").contains(LogRedactor.REDACTED));
        assertTrue(LogRedactor.redact("api_key=abc123").contains(LogRedactor.REDACTED));
    }
}
