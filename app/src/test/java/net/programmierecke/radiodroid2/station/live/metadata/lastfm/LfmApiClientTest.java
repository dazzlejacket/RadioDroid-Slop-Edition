package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * The signing of the Last.fm calls.
 */
class LfmApiClientTest {

    /** The MD5 of a text, calculated the same way the client does it. */
    private static String md5(String text) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("MD5");
        byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder builder = new StringBuilder();
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    @Test
    void theParametersAreSortedAndTheSecretIsAppended() throws Exception {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("b", "2");
        parameters.put("a", "1");

        // Sorted: a1, then b2, then the secret.
        assertEquals(md5("a1b2secret"), LfmApiClient.sign(parameters, "secret"));
    }

    @Test
    void theOrderOfTheParametersDoesNotMatter() {
        Map<String, String> first = new HashMap<>();
        first.put("artist", "Test");
        first.put("track", "Song");

        Map<String, String> second = new HashMap<>();
        second.put("track", "Song");
        second.put("artist", "Test");

        assertEquals(LfmApiClient.sign(first, "secret"), LfmApiClient.sign(second, "secret"));
    }

    @Test
    void theSignatureIsThirtyTwoHexCharacters() {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.scrobble");

        String signature = LfmApiClient.sign(parameters, "secret");

        assertEquals(32, signature.length());
        assertTrue(signature.matches("[0-9a-f]{32}"));
    }

    @Test
    void aDifferentSecretGivesADifferentSignature() {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.scrobble");

        assertNotEquals(LfmApiClient.sign(parameters, "one"), LfmApiClient.sign(parameters, "two"));
    }

    @Test
    void theParametersWithoutANameArePartOfTheSignature() {
        TreeMap<String, String> withName = new TreeMap<>();
        withName.put("artist", "Test");

        TreeMap<String, String> withoutName = new TreeMap<>();
        withoutName.put("album", "Test");

        assertNotEquals(LfmApiClient.sign(withName, "secret"), LfmApiClient.sign(withoutName, "secret"));
    }
}
