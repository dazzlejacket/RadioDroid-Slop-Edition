package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The rule that decides when existing album artwork still belongs to the song. */
class TrackArtworkIdentityTest {

    @Test
    void theSameArtistAndTitleKeepTheirArtwork() {
        assertTrue(TrackArtworkIdentity.sameSong(
                "Snowman", "Blonde Redhead",
                "Snowman", "Blonde Redhead"));
    }

    @Test
    void provenanceAlbumAndFreshnessAreNotPartOfTheIdentity() {
        // TrackArtworkIdentity deliberately accepts only the artist and the
        // title: source, freshness, confidence, album and event time are
        // metadata about the report, not another song.
        assertTrue(TrackArtworkIdentity.sameSong(
                "Snowman", "Blonde Redhead",
                " snowman ", "blonde redhead"));
    }

    @Test
    void anotherTitleIsAnotherSong() {
        assertFalse(TrackArtworkIdentity.sameSong(
                "Snowman", "Blonde Redhead",
                "In Particular", "Blonde Redhead"));
    }

    @Test
    void anotherArtistIsAnotherSong() {
        assertFalse(TrackArtworkIdentity.sameSong(
                "Snowman", "Blonde Redhead",
                "Snowman", "Sia"));
    }

    @Test
    void incompleteSongInformationDoesNotRetainArtwork() {
        assertFalse(TrackArtworkIdentity.sameSong(
                "Snowman", "",
                "Snowman", "Blonde Redhead"));
        assertFalse(TrackArtworkIdentity.sameSong(
                "", "Blonde Redhead",
                "Snowman", "Blonde Redhead"));
    }
}
