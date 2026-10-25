package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The normalisation of the address of an Xtream Codes server.
 */
class XtreamCredentialsTest {

    @Test
    void aPlainAddressIsKept() {
        assertEquals("http://panel.example.com:8080",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com:8080"));
    }

    @Test
    void aTrailingSlashIsRemoved() {
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com/"));
    }

    @Test
    void theNameOfTheScriptIsRemoved() {
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com/get.php"));
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com/player_api.php"));
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com/panel_api.php"));
    }

    @Test
    void theScriptIsRemovedWithTheTrailingSlash() {
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com/get.php/"));
    }

    @Test
    void anAddressWithoutASchemeGetsOne() {
        assertEquals("http://panel.example.com",
                XtreamCredentials.normalizeBaseUrl("panel.example.com"));
    }

    @Test
    void anEmptyAddressIsEmpty() {
        assertEquals("", XtreamCredentials.normalizeBaseUrl(null));
        assertEquals("", XtreamCredentials.normalizeBaseUrl("  "));
    }

    @Test
    void theApiAddressIsBuilt() {
        XtreamCredentials credentials = new XtreamCredentials("http://panel.example.com/get.php", "user", "pass");

        assertEquals("http://panel.example.com/player_api.php", credentials.getPlayerApiUrl());
    }

    @Test
    void theAddressOfAStreamIsBuilt() {
        XtreamCredentials credentials = new XtreamCredentials("http://panel.example.com", "user", "pass");

        assertEquals("http://panel.example.com/live/user/pass/123.ts",
                credentials.getLiveStreamUrl("123", "ts"));
    }

    @Test
    void theExtensionIsNormalised() {
        XtreamCredentials credentials = new XtreamCredentials("http://panel.example.com", "user", "pass");

        assertEquals("http://panel.example.com/live/user/pass/123.m3u8",
                credentials.getLiveStreamUrl("123", ".m3u8"));
        assertEquals("http://panel.example.com/live/user/pass/123.ts",
                credentials.getLiveStreamUrl("123", null));
    }

    @Test
    void anIncompleteAccountIsNotReady() {
        assertFalse(new XtreamCredentials("http://panel.example.com", "", "pass").isComplete());
        assertFalse(new XtreamCredentials("", "user", "pass").isComplete());
        assertFalse(new XtreamCredentials("http://panel.example.com", "user", "").isComplete());
        assertTrue(new XtreamCredentials("http://panel.example.com", "user", "pass").isComplete());
    }
}
