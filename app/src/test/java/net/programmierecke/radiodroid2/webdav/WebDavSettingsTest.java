package net.programmierecke.radiodroid2.webdav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * The URL and directory normalisation of the WebDAV settings.
 */
class WebDavSettingsTest {

    @Test
    void aUrlGetsATrailingSlash() {
        assertEquals("https://example.org/dav/", WebDavSettings.normalizeUrl("https://example.org/dav"));
        assertEquals("https://example.org/dav/", WebDavSettings.normalizeUrl("https://example.org/dav/"));
    }

    @Test
    void onlyHttpAndHttpsAreAccepted() {
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeUrl("ftp://example.org/"));
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeUrl("file:///etc/"));
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeUrl("example.org"));
    }

    @Test
    void aUrlWithCredentialsInItIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> WebDavSettings.normalizeUrl("https://user:secret@example.org/dav/"));
    }

    @Test
    void aUrlWithPathTraversalIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> WebDavSettings.normalizeUrl("https://example.org/dav/../etc/"));
        assertThrows(IllegalArgumentException.class,
                () -> WebDavSettings.normalizeUrl("https://example.org/dav/%2e%2e/"));
    }

    @Test
    void anEmptyUrlIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeUrl("   "));
    }

    @Test
    void aDirectoryLosesItsSlashes() {
        assertEquals("RadioDroid", WebDavSettings.normalizeDirectory("/RadioDroid/"));
        assertEquals("a/b", WebDavSettings.normalizeDirectory("a//b"));
        assertEquals("", WebDavSettings.normalizeDirectory("  "));
    }

    @Test
    void aDirectoryWithTraversalIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeDirectory("../etc"));
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeDirectory("a/../b"));
        assertThrows(IllegalArgumentException.class, () -> WebDavSettings.normalizeDirectory("a\\b"));
    }

    @Test
    void theBaseUrlIsTheUrlPlusTheDirectory() {
        WebDavSettings settings = new WebDavSettings(
                "https://example.org/dav", "RadioDroid", "user", "secret");
        assertEquals("https://example.org/dav/RadioDroid/", settings.getBaseUrl());
    }

    @Test
    void theBaseUrlWithoutADirectoryIsTheUrl() {
        WebDavSettings settings = new WebDavSettings(
                "https://example.org/dav", "user", "secret");
        assertEquals("https://example.org/dav/", settings.getBaseUrl());
    }

    @Test
    void theCredentialsAreRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new WebDavSettings("https://example.org/", "", ""));
    }
}
