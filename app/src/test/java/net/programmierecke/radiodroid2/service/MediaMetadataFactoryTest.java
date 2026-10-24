package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import androidx.media3.common.MediaMetadata;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the metadata model of the media session.
 */
class MediaMetadataFactoryTest {

    @Test
    @DisplayName("The title and the artist are separate values")
    void titleAndArtistAreSeparate() {
        MediaMetadata metadata = MediaMetadataFactory.buildMediaMetadata(
                "Time", "Pink Floyd", "Radio Paradise");

        assertEquals("Time", metadata.title.toString());
        assertEquals("Pink Floyd", metadata.artist.toString());
        assertEquals("Radio Paradise", metadata.albumTitle.toString());
    }

    @Test
    @DisplayName("An empty artist is not set")
    void emptyArtistIsNotSet() {
        MediaMetadata metadata = MediaMetadataFactory.buildMediaMetadata(
                "Time", "", "Radio Paradise");

        assertEquals("Time", metadata.title.toString());
        assertNull(metadata.artist);
    }

    @Test
    @DisplayName("An empty title is not set")
    void emptyTitleIsNotSet() {
        MediaMetadata metadata = MediaMetadataFactory.buildMediaMetadata(
                "", "Pink Floyd", "Radio Paradise");

        assertNull(metadata.title);
        assertEquals("Pink Floyd", metadata.artist.toString());
    }
}
