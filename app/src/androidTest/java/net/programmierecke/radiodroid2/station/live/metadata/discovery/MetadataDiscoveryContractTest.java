package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.Assert.*;
import android.content.Context;
import android.support.v4.media.MediaMetadataCompat;
import androidx.media3.common.MediaMetadata;
import androidx.test.platform.app.InstrumentationRegistry;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;
import net.programmierecke.radiodroid2.station.live.metadata.*;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;

/** Does not change app preferences, stations, imports, Favorites, History or playback. */
public class MetadataDiscoveryContractTest {
    @Test public void princeApostropheReachesRealAndroidSessionFields() {
        String raw = "StreamTitle='Prince - How Come U Don't Love Me';";
        String title = IcyMetadataParser.streamTitle(IcyMetadataParser.parse(
                raw.getBytes(java.nio.charset.StandardCharsets.UTF_8), "truncated"));
        NormalizedTrackMetadata song = TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .rawTitle(title).stationName("Exclusively Prince").album("Exclusively Prince")
                .source(MetadataSource.STREAM).freshness(TrackFreshness.VERIFIED));
        MediaMetadataCompat tags = MediaMetadataFactory.toMediaMetadataCompat(
                MediaMetadataFactory.buildMediaMetadata(song), null);
        assertEquals("How Come U Don't Love Me", tags.getString(MediaMetadataCompat.METADATA_KEY_TITLE));
        assertEquals("Prince", tags.getString(MediaMetadataCompat.METADATA_KEY_ARTIST));
        assertEquals("Exclusively Prince", tags.getString(MediaMetadataCompat.METADATA_KEY_ALBUM));
    }
    @Test public void recentPlayLogDoesNotOfferUnverifiedSongToPanoOrCar() {
        NormalizedTrackMetadata song = TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .rawTitle("Song").rawArtist("Artist").stationName("Station").album("Station")
                .source(MetadataSource.DISCOVERY).freshness(TrackFreshness.RECENT));
        MediaMetadata tags = MediaMetadataFactory.buildMediaMetadata(song);
        assertNull(tags.title);
        assertNull(tags.artist);
        assertFalse(song.mayPublishSongTags());
    }
    @Test public void documentedPublicAzuraSourceCompletesWithFreshMatchOrSafeAbsence() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (InputStream input = context.getAssets().open("metadata_sources.json")) {
            byte[] buffer = new byte[4096]; int n;
            while ((n = input.read(buffer)) != -1) data.write(buffer, 0, n);
        }
        DiscoveryRegistry registry = new DiscoveryRegistry(new String(data.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
        CountDownLatch result = new CountDownLatch(1);
        AtomicReference<DiscoveryTrack> observed = new AtomicReference<>();
        try (MetadataDiscovery discovery = new MetadataDiscovery(new OkHttpClient.Builder()
                .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                        .header("User-Agent", "RadioDroid2 metadata validation").build())).build(), registry,
                (token, track) -> { observed.set(track); result.countDown(); })) {
            discovery.select("https://demo.azuracast.com/listen/azuratest_radio/radio.mp3", "manual", "azuratest-radio", true);
            assertTrue("Discovery completed within its startup and request budgets", result.await(26, TimeUnit.SECONDS));
            if (observed.get() != null) {
                assertTrue(observed.get().fresh(System.currentTimeMillis()));
                net.programmierecke.radiodroid2.logging.AppLog.i("MetadataContract",
                        "Azura exact station matched, timestamp=" + observed.get().stamp);
            } else {
                net.programmierecke.radiodroid2.logging.AppLog.i("MetadataContract",
                        "Azura returned no fresh exact match; no song published");
            }
        }
    }
}
