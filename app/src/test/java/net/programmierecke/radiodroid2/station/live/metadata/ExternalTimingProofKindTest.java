package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

/**
 * Which proof lets the song of an outside service become the song that plays
 * now.
 *
 * <p>The player shows the song and writes the proof into the log, so the two
 * must never be two different decisions. These tests walk the three proofs
 * one by one and check which one the verifier names.</p>
 */
class ExternalTimingProofKindTest {

    private static final String STATION = "station-uuid";

    /** The wall clock time at which the playback of the station started. */
    private static final long START = 1_000_000L;
    /** The delay of the station: the platform is this far ahead of the audio. */
    private static final long DELAY = 12_000L;

    private NormalizedTrackMetadata song(String artist, String title, MetadataSource source) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId(STATION).stationName("Station").album("Station")
                .rawArtist(artist).rawTitle(title).source(source)
                .freshness(source.isExternalService() ? TrackFreshness.RECENT : TrackFreshness.VERIFIED));
    }

    @Test void theTagsOfTheStreamAreTheStrongestProof() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, START);
        verifier.observeAudio(song("Greylock Mansion", "Catafalque", MetadataSource.STREAM), START);

        NormalizedTrackMetadata external = song("Greylock Mansion", "Catafalque", MetadataSource.DISCOVERY);
        assertEquals(ExternalTimingVerifier.Proof.NATIVE_TAG,
                verifier.proof(external, START + 500, "", 0, false));
    }

    @Test void theAnnouncementOfTheStreamProvesASongWithoutAnyTag() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, START);
        verifier.observeAnnouncement("First", "Song one", 0, START);
        verifier.observePlatformSong("First", "Song one", 0, START + 500);
        verifier.observeAnnouncement("Second", "Song two", 200_000, START + 200_000);
        verifier.observePlatformSong("Second", "Song two", 0, START + 200_500);

        NormalizedTrackMetadata external = song("Second", "Song two", MetadataSource.DISCOVERY);
        assertEquals(ExternalTimingVerifier.Proof.ANNOUNCEMENT,
                verifier.proof(external, START + 201_000, "", 0, false));
    }

    @Test void theMeasuredDelayProvesASongWhoseNameTheStreamWritesDifferently() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, START);
        // Three song changes of the audio, each of them named by the platform
        // with the same delay of the station.
        verifier.observeAnnouncement("First", "Song one", 0, START);
        verifier.observePlatformSong("First", "Song one (Remastered)", START + DELAY, START + DELAY + 500);
        verifier.observeAnnouncement("Second", "Song two", 200_000, START + 200_000);
        verifier.observePlatformSong("Second", "Song two (Remastered)", START + 200_000 + DELAY,
                START + 200_000 + DELAY + 500);
        verifier.observeAnnouncement("Third", "Song three", 400_000, START + 400_000);
        verifier.observePlatformSong("Third", "Song three (Remastered)", START + 400_000 + DELAY,
                START + 400_000 + DELAY + 500);

        NormalizedTrackMetadata external = song("Third", "Song three (Remastered)", MetadataSource.DISCOVERY);
        // The name of the stream and the name of the platform are different
        // texts, so only the timing of the station can prove the song.
        assertEquals(ExternalTimingVerifier.Proof.DELAY,
                verifier.proof(external, START + 400_000 + DELAY + 1000, "", START + 400_000 + DELAY, false));
    }

    @Test void aSongThatNothingProvesStaysUnproven() {
        ExternalTimingVerifier verifier = new ExternalTimingVerifier();
        verifier.beginStation(STATION, START);
        verifier.observeAnnouncement("First", "Song one", 0, START);
        verifier.observePlatformSong("First", "Song one", 0, START + 500);

        NormalizedTrackMetadata external = song("Second", "Song two", MetadataSource.DISCOVERY);
        assertEquals(ExternalTimingVerifier.Proof.NONE,
                verifier.proof(external, START + 1000, "", 0, false));
    }
}
