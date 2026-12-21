package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;

class AutomaticMetadataPolicyTest {
    private static final long NOW = 1793448000000L;
    private NormalizedTrackMetadata normalized(MetadataSource source, TrackFreshness freshness, long stamp) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId("station").stationName("Station").album("Station").rawArtist("Prince")
                .rawTitle("How Come U Don't Love Me").source(source).freshness(freshness).eventStamp(stamp));
    }
    @Test void apostropheAndSemicolonSurviveIcyParsing() {
        assertEquals("Prince - How Come U Don't Love Me", IcyMetadataParser.streamTitle(IcyMetadataParser.parse(
                "StreamTitle='Prince - How Come U Don't Love Me';StreamUrl='https://example.org';")));
        assertEquals("Prince - Don't; Stop", IcyMetadataParser.streamTitle(IcyMetadataParser.parse(
                "StreamTitle='Prince - Don't; Stop';StreamUrl='https://example.org';")));
        assertEquals("", IcyMetadataParser.streamTitle(IcyMetadataParser.parse("")));
    }
    @Test void rawMedia3BytesTakePrecedenceOverAlreadyDecodedTitle() {
        byte[] raw = "StreamTitle='Prince - How Come U Don't Love Me';".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals("Prince - How Come U Don't Love Me", IcyMetadataParser.streamTitle(
                IcyMetadataParser.parse(raw, "Prince - How Come U Don")));
        byte[] latin = "StreamTitle='José - Café';".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        assertEquals("José - Café", IcyMetadataParser.streamTitle(IcyMetadataParser.parse(latin, null)));
        assertEquals("", IcyMetadataParser.streamTitle(IcyMetadataParser.parse(
                "StreamTitle='';".getBytes(java.nio.charset.StandardCharsets.UTF_8), "old song")));
    }
    @Test void timestampBoundariesAreConservative() {
        assertEquals(TrackFreshness.UNKNOWN, MetadataFreshness.classify(0, NOW));
        assertEquals(TrackFreshness.RECENT, MetadataFreshness.classify(NOW - 360000, NOW));
        assertEquals(TrackFreshness.STALE, MetadataFreshness.classify(NOW - 360001, NOW));
        assertEquals(TrackFreshness.STALE, MetadataFreshness.classify(NOW + 30001, NOW));
    }
    @Test void embeddedMetadataWinsAndStaleXmCannotWin() {
        assertTrue(MetadataProviderChoice.preferEmbedded(normalized(MetadataSource.STREAM, TrackFreshness.VERIFIED, 0)));
        ProviderTrack xm = new ProviderTrack(MetadataSource.XMPLAYLIST, "Prince", "Song", NOW, "id", "1");
        assertSame(xm, MetadataProviderChoice.freshTrack(xm, NOW));
        assertNull(MetadataProviderChoice.freshTrack(xm, NOW + 360001));
        assertSame(xm, MetadataProviderChoice.choose(MetadataProvider.XMPLAYLIST, xm, null));
    }
    @Test void repeatedAndEnrichedTrackIsOneEvent() {
        TrackEventTracker tracker = new TrackEventTracker();
        assertTrue(tracker.isNewEvent(normalized(MetadataSource.STREAM, TrackFreshness.VERIFIED, 0)));
        for (int i = 0; i < 100; i++) assertFalse(tracker.isNewEvent(normalized(MetadataSource.STREAM, TrackFreshness.VERIFIED, 0)));
        assertFalse(tracker.isNewEvent(normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW)));
        assertFalse(tracker.isNewEvent(normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW)));
        assertTrue(tracker.isNewEvent(normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW + 240000)));
        tracker.reset();
        assertTrue(tracker.isNewEvent(normalized(MetadataSource.STREAM_ID3, TrackFreshness.VERIFIED, 0)));
    }
    @Test void pausedOrStaleMetadataCannotAddListeningHistory() {
        NormalizedTrackMetadata stream = normalized(MetadataSource.STREAM, TrackFreshness.VERIFIED, 0);
        assertFalse(stream.shouldRecordEvent(false));
        assertTrue(stream.shouldRecordEvent(true));
        assertTrue(normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW).shouldRecordEvent(true));
        assertFalse(normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW).shouldRecordEvent(false));
        assertFalse(normalized(MetadataSource.DISCOVERY, TrackFreshness.STALE, NOW).shouldRecordEvent(true));
        assertFalse(normalized(MetadataSource.DISCOVERY, TrackFreshness.UNKNOWN, 0).shouldRecordEvent(true));
    }
    @Test void audioTagsRemainSeparatedForAndroidAutoAndPano() {
        androidx.media3.common.MediaMetadata tags = MediaMetadataFactory.buildMediaMetadata(
                normalized(MetadataSource.STREAM_ID3, TrackFreshness.VERIFIED, 0));
        assertEquals("How Come U Don't Love Me", tags.title.toString());
        assertEquals("Prince", tags.artist.toString());
        assertEquals("Station", tags.albumTitle.toString());
    }
    @Test void freshDiscoveryPublishesForPanoAndStaleExternalLogIsWithheld() {
        androidx.media3.common.MediaMetadata freshTags = MediaMetadataFactory.buildMediaMetadata(
                normalized(MetadataSource.DISCOVERY, TrackFreshness.RECENT, NOW));
        assertEquals("How Come U Don't Love Me", freshTags.title.toString());
        assertEquals("Prince", freshTags.artist.toString());
        assertEquals("Station", freshTags.albumTitle.toString());

        androidx.media3.common.MediaMetadata staleTags = MediaMetadataFactory.buildMediaMetadata(
                normalized(MetadataSource.DISCOVERY, TrackFreshness.STALE, NOW));
        assertNull(staleTags.title);
        assertNull(staleTags.artist);
        assertEquals("Station", staleTags.albumTitle.toString());

        androidx.media3.common.MediaMetadata undatedTags = MediaMetadataFactory.buildMediaMetadata(
                normalized(MetadataSource.DISCOVERY, TrackFreshness.UNKNOWN, 0));
        assertNull(undatedTags.title);
        assertNull(undatedTags.artist);
        assertEquals("Station", undatedTags.albumTitle.toString());
    }
}
