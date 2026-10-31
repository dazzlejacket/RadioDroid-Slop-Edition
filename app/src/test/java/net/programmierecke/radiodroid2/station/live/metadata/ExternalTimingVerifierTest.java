package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;

class ExternalTimingVerifierTest {
    private NormalizedTrackMetadata song(String title,MetadataSource source,long stamp) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId("station").stationName("Station").album("Station")
                .rawArtist("Artist").rawTitle(title).eventStamp(stamp).source(source)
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
}
