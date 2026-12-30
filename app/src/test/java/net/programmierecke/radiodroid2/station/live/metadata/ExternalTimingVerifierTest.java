package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;

class ExternalTimingVerifierTest {
    private NormalizedTrackMetadata song(String title,MetadataSource source,long stamp) {
        return songWithArtist("Artist",title,source,stamp);
    }
    private NormalizedTrackMetadata songWithArtist(String artist,String title,MetadataSource source,long stamp) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId("station").stationName("Station").album("Station")
                .rawArtist(artist).rawTitle(title).eventStamp(stamp).source(source)
                .freshness(source.isExternalService()?TrackFreshness.RECENT:TrackFreshness.VERIFIED));
    }
    @Test void recentHttpDataAloneNeverVerifiesAudio() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        assertFalse(verifier.verify(song("Song",MetadataSource.DISCOVERY,100000),110000));
        assertEquals(-1,verifier.stableDelayMillis());
    }
    @Test void exactAudioCorroborationLetsExternalFieldsReachSessionModel() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.observeAudio(song("Song",MetadataSource.STREAM,0),100000);
        NormalizedTrackMetadata external=song("Song",MetadataSource.DISCOVERY,95000);
        assertTrue(verifier.verify(external,105000));
        NormalizedTrackMetadata confirmed=external.withFreshness(TrackFreshness.VERIFIED);
        assertTrue(confirmed.mayPublishSongTags());
        assertEquals("Song",MediaMetadataFactory.buildMediaMetadata(confirmed).title.toString());
        assertEquals("Artist",MediaMetadataFactory.buildMediaMetadata(confirmed).artist.toString());
        assertEquals(TrackFreshness.RECENT,external.getFreshness());
    }
    @Test void wrongSongExpiredAnchorAndPauseAreRejected() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.observeAudio(song("Song",MetadataSource.STREAM,0),100000);
        assertFalse(verifier.verify(song("Other",MetadataSource.DISCOVERY,95000),105000));
        assertFalse(verifier.verify(song("Song",MetadataSource.DISCOVERY,95000),115001));
        verifier.reset();
        assertFalse(verifier.verify(song("Song",MetadataSource.DISCOVERY,95000),105000));
    }
    @Test void delayNeedsThreeIndependentTransitionsAndNeverPredictsFutureSongs() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.observeAudio(song("initial-mid-song",MetadataSource.STREAM,0),100000);
        for(int i=1;i<=3;i++) {
            long stamp=100000L+i*180000;
            verifier.observeAudio(song("Song"+i,MetadataSource.STREAM,0),stamp+10000);
            assertTrue(verifier.verify(song("Song"+i,MetadataSource.DISCOVERY,stamp),stamp+11000));
            assertTrue(verifier.verify(song("Song"+i,MetadataSource.DISCOVERY,stamp),stamp+12000));
            if(i<3)assertEquals(-1,verifier.stableDelayMillis());
        }
        assertEquals(10000,verifier.stableDelayMillis());
        assertFalse(verifier.verify(song("Predicted next song",MetadataSource.DISCOVERY,900000),910000));
    }
    @Test void variableDelayIsNotAConstantCalibration() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.observeAudio(song("initial",MetadataSource.STREAM,0),100000);
        for(int i=1;i<=3;i++) {
            long stamp=100000L+i*180000;
            verifier.observeAudio(song("Song"+i,MetadataSource.STREAM,0),stamp+i*10000);
            verifier.verify(song("Song"+i,MetadataSource.DISCOVERY,stamp),stamp+i*10000+1000);
        }
        assertEquals(-1,verifier.stableDelayMillis());
    }
    @Test void rendererProgressNotReadyStateOwnsTheTimingWindow() {
        assertFalse(ExternalTimingVerifier.audioTimingActive(true,false,0,100000));
        assertTrue(ExternalTimingVerifier.audioTimingActive(true,false,100000,104000));
        assertFalse(ExternalTimingVerifier.audioTimingActive(true,false,100000,104001));
        assertFalse(ExternalTimingVerifier.audioTimingActive(false,false,100000,101000));
        assertFalse(ExternalTimingVerifier.audioTimingActive(true,true,100000,101000));
        assertFalse(ExternalTimingVerifier.pendingTagIsRecent(100000,105001));
        assertTrue(ExternalTimingVerifier.pendingTagIsRecent(100000,105000));
    }
    @Test void reobservingTheCurrentStreamTagRenewsTheNativeProofLease() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.beginStation("station",90000);
        verifier.observeAudio(song("Song",MetadataSource.STREAM,0),100000);
        assertTrue(verifier.verify(song("Song",MetadataSource.DISCOVERY,95000),114999));
        assertFalse(verifier.verify(song("Song",MetadataSource.DISCOVERY,95000),115001));
        verifier.observeAudio(song("Song",MetadataSource.STREAM,0),114999);
        assertTrue(verifier.verify(song("Song",MetadataSource.DISCOVERY,95000),129998),
                "the latest live stream tag remains current evidence while it remains published");
    }
    @Test void nativeTagProofSurvivesARendererProgressGap() {
        assertTrue(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.NATIVE_TAG,false,true));
        assertTrue(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.NATIVE_TAG,true,true));
        assertFalse(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.NATIVE_TAG,true,false),
                "a rewind or a pause is not live native-tag evidence");
        assertFalse(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.ANNOUNCEMENT,false,true));
        assertTrue(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.ANNOUNCEMENT,true,false));
        assertFalse(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.DELAY,false,true));
        assertTrue(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.DELAY,true,false));
        assertFalse(ExternalTimingVerifier.mayUseProof(ExternalTimingVerifier.Proof.NONE,true,true));
    }
    @Test void proxyAliasRequiresThreeDistinctAudioTransitionsPerSourceBinding() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.observeAudio(song("Initial",MetadataSource.STREAM,0),100000);
        for(int i=1;i<=3;i++) {
            long now=100000+i*180000;
            verifier.observeAudio(song("Song"+i,MetadataSource.STREAM,0),now);
            assertTrue(verifier.verify(song("Song"+i,MetadataSource.DISCOVERY,now-1000),now+1000,"source-one"));
            assertEquals(i==3,verifier.proxyIdentityCorroborated());
        }
        assertTrue(verifier.verify(song("Song3",MetadataSource.DISCOVERY,639000),641000,"source-two"));
        assertFalse(verifier.proxyIdentityCorroborated());
    }
    @Test void reversedStreamOrderStillProvesTheSameSongIdentity() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.beginStation("station",100000);
        // KEXP sometimes writes Title - Artist in the stream while its API carries
        // the two values in explicit fields. The reversal is the same audio event.
        verifier.observeAudio(songWithArtist("Song","Artist",MetadataSource.STREAM,0),110000);
        assertTrue(verifier.verify(songWithArtist("Artist","Song",MetadataSource.DISCOVERY,105000),112000));

        for(int i=1;i<=2;i++) {
            long now=100000L+i*180000;
            verifier.observeAnnouncement("Song"+i,"Artist"+i,now-1000,now);
            verifier.observePlatformSong("Artist"+i,"Song"+i,now-2000,now+1000);
        }
        assertEquals(2,verifier.corroborations());
        assertTrue(verifier.verifiedByAnnouncement("Artist2","Song2",100000L+2*180000+2000));
    }
    @Test void kexpStreamAlbumSuffixDoesNotHideTheStructuredSongIdentity() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.beginStation("station",100000);
        // Measured on KEXP 2026-12-29: StreamTitle was "Julia - Crate - Crate"
        // while the station API carried artist=Crate, song=Julia, album=Crate.
        // The normaliser cannot know that order from the ambiguous stream text,
        // so it initially reads artist=Julia and title="Crate - Crate".
        verifier.observeAudio(songWithArtist("Julia","Crate - Crate",MetadataSource.STREAM,0),110000);
        assertTrue(verifier.verify(songWithArtist("Crate","Julia",MetadataSource.DISCOVERY,105000),112000));

        verifier.beginStation("station",100000);
        verifier.observeAudio(songWithArtist("Julia","Crate - A Different Album",MetadataSource.STREAM,0),110000);
        assertTrue(verifier.verify(songWithArtist("Crate","Julia",MetadataSource.DISCOVERY,105000),112000));
        assertFalse(verifier.verify(songWithArtist("A Different Album","Julia",MetadataSource.DISCOVERY,105000),112000));
    }
    @Test void kexpReplacementLetterStillProvesTheSameSongIdentity() {
        ExternalTimingVerifier verifier=new ExternalTimingVerifier();
        verifier.beginStation("station",100000);
        // Measured on KEXP 2026-12-29: the stream itself contained the
        // replacement character in "Petrodollar (Part 1) - G�S - From The
        // River To The Sea" while the station API wrote the artist as GÅS.
        verifier.observeAudio(songWithArtist("Petrodollar (Part 1)",
                "G�S - From The River To The Sea",MetadataSource.STREAM,0),110000);
        assertTrue(verifier.verify(songWithArtist("GÅS","Petrodollar (Part 1)",
                MetadataSource.DISCOVERY,105000),112000));
        assertFalse(verifier.verify(songWithArtist("GOATS","Petrodollar (Part 1)",
                MetadataSource.DISCOVERY,105000),112000));
    }
}
