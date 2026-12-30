package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.media3.common.MediaMetadata;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;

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

    @Test
    @DisplayName("Artwork album is only a fallback, never an override")
    void artworkAlbumIsOnlyAFallback() {
        assertTrue(MediaMetadataFactory.shouldUseArtworkAlbum("", "KEXP 90.3"));
        assertTrue(MediaMetadataFactory.shouldUseArtworkAlbum("KEXP 90.3", "KEXP 90.3"));
        assertFalse(MediaMetadataFactory.shouldUseArtworkAlbum("Tarantula", "KEXP 90.3"));
    }
    @Test
    @DisplayName("A station scrobble opt-out keeps the song out of the media session")
    void stationScrobbleOptOutKeepsSongOutOfMediaSession() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationId("station")
                        .stationName("Ten Club Radio")
                        .album("Ten Club Radio")
                        .rawArtist("Pearl Jam")
                        .rawTitle("In Hiding")
                        .source(MetadataSource.STREAM)
                        .freshness(TrackFreshness.VERIFIED));

        MediaMetadata metadata = MediaMetadataFactory.buildMediaMetadata(track, false);

        assertNull(metadata.title);
        assertNull(metadata.artist);
        assertEquals("Ten Club Radio", metadata.albumTitle.toString());
    }

}
