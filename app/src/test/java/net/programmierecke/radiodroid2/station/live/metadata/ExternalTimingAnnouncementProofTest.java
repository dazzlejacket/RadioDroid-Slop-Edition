package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * The proof that lets a song of an outside service become the song that plays
 * now, for a station whose stream names its songs only now and then.
 */
class ExternalTimingAnnouncementProofTest {

    private static final String STATION = "station-uuid";

    private NormalizedTrackMetadata song(String artist, String title, MetadataSource source) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId(STATION).stationName("Station").album("Station")
                .rawArtist(artist).rawTitle(title).source(source)
                .freshness(source.isExternalService() ? TrackFreshness.RECENT : TrackFreshness.VERIFIED));
    }

    @Test void oneAgreementIsNotAProof() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("Greylock Mansion", "Catafalque", 1000, 100000);
        verifier.observePlatformSong("Greylock Mansion", "Catafalque", 0, 100500);
        assertEquals(1, verifier.corroborations());
        assertFalse(verifier.verifiedByAnnouncement("Greylock Mansion", "Catafalque", 101000));
    }

    @Test void twoSongChangesMakeTheProof() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("Greylock Mansion", "Catafalque", 1000, 100000);
        verifier.observePlatformSong("Greylock Mansion", "Catafalque", 0, 100500);
        verifier.observeAnnouncement("Kamuran Akkor", "Ikimiz Bir Fidanimiz", 200000, 300000);
        verifier.observePlatformSong("Kamuran Akkor", "Ikimiz Bir Fidanimiz", 0, 300500);
        assertEquals(2, verifier.corroborations());
        assertTrue(verifier.verifiedByAnnouncement("Kamuran Akkor", "Ikimiz Bir Fidanimiz", 301000));
    }

    @Test void aServiceThatIsBehindIsNotProven() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("First", "Song one", 1000, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("Second", "Song two", 200000, 300000);
        verifier.observePlatformSong("Second", "Song two", 0, 300500);
        // The stream already announced another song, the service still names
        // the old one: the service is behind and proves nothing.
        verifier.observeAnnouncement("Third", "Song three", 400000, 500000);
        assertFalse(verifier.verifiedByAnnouncement("Second", "Song two", 500500));
    }

    @Test void anExpiredAnnouncementProvesNothing() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("First", "Song one", 1000, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("Second", "Song two", 200000, 300000);
        verifier.observePlatformSong("Second", "Song two", 0, 300500);
        assertFalse(verifier.verifiedByAnnouncement("Second", "Song two",
                300000 + ExternalTimingVerifier.ANCHOR_LEASE_MS + 1));
    }

    @Test void theTwoWaysOfWritingASongAreTheSameSong() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("Trubadurzy", "Uśmiechajcie się dziewczęta", 1000, 100000);
        verifier.observePlatformSong("Trubadurzy", "Uśmiechajcie się dziewczęta", 0, 100500);
        verifier.observeAnnouncement("Greylock Mansion", "Catafalque", 200000, 300000);
        // The service writes the same name with entities and in quotes.
        verifier.observePlatformSong("Greylock Mansion", "Catafalque", 0, 300500);
        assertEquals(2, verifier.corroborations());
        assertTrue(verifier.verifiedByAnnouncement("Greylock Mansion", "Catafalque", 301000));
    }

    @Test void aProvenSongIsPublishedAndAnUnprovenOneIsNot() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("First", "Song one", 1000, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("Second", "Song two", 200000, 300000);
        verifier.observePlatformSong("Second", "Song two", 0, 300500);

        NormalizedTrackMetadata proven = song("Second", "Song two", MetadataSource.DISCOVERY)
                .withFreshness(TrackFreshness.VERIFIED);
        assertTrue(proven.mayPublishSongTags());
        assertTrue(verifier.verifiedByAnnouncement(proven.getSongArtist(), proven.getSongTitle(), 301000));

        NormalizedTrackMetadata recent = song("Second", "Song two", MetadataSource.DISCOVERY);
        assertEquals(TrackFreshness.RECENT, recent.getFreshness());
        assertTrue(recent.mayPublishSongTags());

        NormalizedTrackMetadata stale = recent.withFreshness(TrackFreshness.STALE);
        assertFalse(stale.mayPublishSongTags());

        NormalizedTrackMetadata undated = recent.withFreshness(TrackFreshness.UNKNOWN);
        assertFalse(undated.mayPublishSongTags());
    }

    @Test void aStationWithoutAnnouncementsNeverProvesAnything() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observePlatformSong("Second", "Song two", 0, 300500);
        assertFalse(verifier.verifiedByAnnouncement("Second", "Song two", 301000));
    }

    @Test void theEscapedFormOfTheNameIsTheSameSong() {
        // The station writes the name plainly in the stream and writes it in
        // quotes with the quotes inside the name escaped on its platform. The
        // two shapes have to be the same song, or the proof of the timing
        // fails for the shape of the text and not for the song.
        String plain = "Mississippi Belle - Lazy [US, Outsider, Pop, Rock, Jazz] (1985): It's also strange";
        String quoted = "'Mississippi Belle - Lazy [US, Outsider, Pop, Rock, Jazz] (1985): It\\'s also strange'";
        NormalizedTrackMetadata fromStream = song("", plain, MetadataSource.STREAM);
        NormalizedTrackMetadata fromPlatform = song("", quoted, MetadataSource.DISCOVERY);
        assertEquals(fromStream.getSongTitle(), fromPlatform.getSongTitle());
        assertEquals(fromStream.getSongArtist(), fromPlatform.getSongArtist());

        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement(fromStream.getSongArtist(), fromStream.getSongTitle(), 1000, 100000);
        verifier.observePlatformSong(fromPlatform.getSongArtist(), fromPlatform.getSongTitle(), 0, 100500);
        assertEquals(1, verifier.corroborations());
    }

    @Test void theAgreementCountsInBothOrders() {
        // The service may name the song a moment before the stream names it.
        // The agreement still holds and has to be counted.
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("First", "Song one", 1000, 101000);
        assertEquals(1, verifier.corroborations());
        verifier.observePlatformSong("Second", "Song two", 0, 300500);
        verifier.observeAnnouncement("Second", "Song two", 200000, 301000);
        assertEquals(2, verifier.corroborations());
        assertTrue(verifier.verifiedByAnnouncement("Second", "Song two", 302000));
    }

    @Test void theSameSongIsOnlyCountedOnce() {
        // A station writes the same name again and again while the song plays.
        // That is one song change, not several.
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("First", "Song one", 1000, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("First", "Song one", 2000, 101000);
        verifier.observePlatformSong("First", "Song one", 0, 101500);
        assertEquals(1, verifier.corroborations());
    }

    @Test void aNewStationForgetsTheAgreementsOfTheOldOne() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, 100000);
        verifier.observeAnnouncement("First", "Song one", 1000, 100000);
        verifier.observePlatformSong("First", "Song one", 0, 100500);
        verifier.observeAnnouncement("Second", "Song two", 200000, 300000);
        verifier.observePlatformSong("Second", "Song two", 0, 300500);
        assertEquals(2, verifier.corroborations());
        verifier.beginStation("another-station", 400000);
        assertEquals(0, verifier.corroborations());
    }
}
