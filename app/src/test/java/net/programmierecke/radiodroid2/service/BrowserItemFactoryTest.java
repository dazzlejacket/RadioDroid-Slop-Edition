package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.net.Uri;

import androidx.media3.common.MediaItem;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the items of the browse tree.
 */
class BrowserItemFactoryTest {

    @Test
    @DisplayName("A station is a playable item")
    void stationIsPlayable() {
        MediaItem item = BrowserItemFactory.stationItem("id-1", "Radio Paradise",
                "United States", Uri.parse("https://example.org/icon.png"));

        assertEquals("id-1", item.mediaId);
        assertEquals("Radio Paradise", item.mediaMetadata.title.toString());
        assertEquals("United States", item.mediaMetadata.subtitle.toString());
        assertFalse(Boolean.TRUE.equals(item.mediaMetadata.isBrowsable));
        assertTrue(Boolean.TRUE.equals(item.mediaMetadata.isPlayable));
        assertEquals(Uri.parse("https://example.org/icon.png"), item.mediaMetadata.artworkUri);
    }

    @Test
    @DisplayName("A node is a browsable item")
    void nodeIsBrowsable() {
        MediaItem item = BrowserItemFactory.browsableItem("__GENRES__", "Genres", null);

        assertEquals("__GENRES__", item.mediaId);
        assertEquals("Genres", item.mediaMetadata.title.toString());
        assertTrue(Boolean.TRUE.equals(item.mediaMetadata.isBrowsable));
        assertFalse(Boolean.TRUE.equals(item.mediaMetadata.isPlayable));
    }

    @Test
    @DisplayName("An item without an icon has no artwork")
    void itemWithoutIconHasNoArtwork() {
        MediaItem item = BrowserItemFactory.stationItem("id-2", "Radio", "", null);

        assertEquals("", item.mediaMetadata.subtitle.toString());
        assertEquals(null, item.mediaMetadata.artworkUri);
    }
}
