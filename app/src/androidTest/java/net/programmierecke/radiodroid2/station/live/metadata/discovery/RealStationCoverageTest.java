package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import androidx.test.platform.app.InstrumentationRegistry;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.players.PlayerWrapper;
import net.programmierecke.radiodroid2.players.exoplayer.ExoPlayerWrapper;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.experimental.categories.Category;
import static org.junit.Assert.*;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.OkHttpClient;

/**
 * The stations of the real internet, as they are.
 *
 * <p>This check needs the real network: it plays the streams of real radio
 * stations and measures how far the metadata of the stream is away from the
 * metadata of the audio. The requests of the app go to a server of the checks
 * while the checks of the workspace run, so this check takes the interceptor
 * of the checks away before it begins.</p>
 *
 * <p>Because of that, this check is not part of the hermetic run. It carries
 * the mark {@link net.programmierecke.radiodroid2.tests.LiveNetwork}, and the
 * run of the hermetic checks leaves it out:</p>
 *
 * <pre>
 * gradlew connectedFreeDebugAndroidTest -PliveNetworkTests
 * </pre>
 *
 * <p>The check does not write into the data of the user: it does not touch the
 * stations, the favourites, the history, the settings or the recordings.</p>
 */
@Category(net.programmierecke.radiodroid2.tests.LiveNetwork.class)
public class RealStationCoverageTest {
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final String[][] STATIONS = {
        {"Viqui Radio", "azuracast", "https://www.viquiradio.cat/listen/viquiradio/viquiradio.mp3"},
        {"ViPS Radio", "azuracast", "https://azuracast.streams.gr/listen/vipsradio/radio.mp3"},
        {"MansionNET Radio", "azuracast", "https://radio.inthemansion.com/listen/mansionnet/radio.mp3"},
        {"Sillylaird Radio", "icecast", "https://radio.sillylaird.ca/stream"},
        {"Arabesk FM", "shoutcast", "http://yayin.arabeskfm.biz:8042/stream"},
        {"LFM", "infomaniak", "https://lausannefm.ice.infomaniak.ch/lausannefm-high.mp3"},
        {"One FM", "infomaniak", "https://onefm.ice.infomaniak.ch/onefm-high.mp3"},
        {"Ibero 90.9 (negative own mount)", "icecast", "http://noasrv.caster.fm:10182/live"},
        {"Caster shared-host AutoDJ (unnamed mount)", "icecast", "https://noasrv.caster.fm:10182/autodj"}
    };

    private static final class Observation {
        ExoPlayerWrapper player;
        MediaSessionCompat session;
        DiscoveryTrack external;
        final ExternalTimingVerifier timing = new ExternalTimingVerifier();
        NormalizedTrackMetadata audio;
        boolean playing, running = true, externalMatched, externalVerified;
        long maxPosition, audioTagAt, progressAt, sourceStamp;
        boolean requiresAudioIdentity;
        String nativeTitle = "", nativeArtist = "", externalTitle = "", externalArtist = "";
        int errors;
        String expectedTitle="", expectedArtist="";
    }

    @Before
    public void useTheNetworkOfThePhone() {
        // The requests of the app go to a server of the checks while the
        // checks of the workspace run. This check needs the stations of the
        // real internet, so the interceptor of the checks goes away.
        final Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ((RadioDroidApp) target.getApplicationContext()).useTheRealNetwork();
    }

    @Test public void measureActualCoverageWithoutStationRegistry() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context artifactsContext = target;
        OkHttpClient client = ((RadioDroidApp) target.getApplicationContext()).getHttpClient();
        JSONArray rows = new JSONArray();
        int audioSuccesses = 0;
        for (String[] station : STATIONS) {
            Observation seen = new Observation();
            String id = station[0];
            MetadataDiscovery discovery = new MetadataDiscovery(client,
                    new DiscoveryRegistry("{\"version\":1,\"sources\":[]}"), (token, track) -> main.post(() -> {
                        if (!seen.running) return;
                        seen.external = track;
                        if (track != null) {
                            seen.externalMatched = true;
                            seen.sourceStamp = track.stamp;
                            seen.requiresAudioIdentity = track.requiresAudioIdentity;
                            seen.externalTitle = track.title;
                            seen.externalArtist = track.artist;
                            corroborate(seen, id);
                        }
                    }), 0);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                seen.session = new MediaSessionCompat(target, "metadata-coverage-contract");
                seen.session.getController().registerCallback(new android.support.v4.media.session.MediaControllerCompat.Callback() {
                    @Override public void onMetadataChanged(MediaMetadataCompat delivered) {
                        if (!seen.running || delivered == null || seen.expectedTitle.isEmpty()) return;
                        if (seen.expectedTitle.equals(delivered.getString(MediaMetadataCompat.METADATA_KEY_TITLE))
                                && seen.expectedArtist.equals(delivered.getString(MediaMetadataCompat.METADATA_KEY_ARTIST))) {
                            seen.externalVerified = true;
                        }
                    }
                },main);
                seen.player = new ExoPlayerWrapper();
                seen.player.setStateListener(new PlayerWrapper.PlayListener() {
                    public void onStateChanged(PlayState state) { main.post(() -> seen.playing = state == PlayState.Playing); }
                    public void onAudioPositionAdvancing(long observedAt) {
                        main.post(() -> {
                            if (!seen.running) return;
                            seen.progressAt = observedAt;
                            if (seen.audio != null && seen.playing
                                    && ExternalTimingVerifier.pendingTagIsRecent(seen.audioTagAt, System.currentTimeMillis())) {
                                seen.timing.observeAudio(seen.audio,System.currentTimeMillis());
                                corroborate(seen,id);
                            }
                        });
                    }
                    public void onPlayerWarning(int message) { }
                    public void onPlayerError(int message) { main.post(() -> seen.errors++); }
                    public void onDataSourceShoutcastInfo(ShoutcastInfo info, boolean hls) { }
                    public void onDataSourceStreamLiveInfo(StreamLiveInfo info) {
                        main.post(() -> {
                            if (!seen.running) return;
                            NormalizedTrackMetadata audio = normalize(info.getRawArtist(),info.getRawTitle(),id,
                                    MetadataSource.STREAM,0,TrackFreshness.VERIFIED);
                            seen.audio = audio;
                            seen.audioTagAt = System.currentTimeMillis();
                            seen.nativeArtist = audio.getSongArtist(); seen.nativeTitle = audio.getSongTitle();
                            if (ExternalTimingVerifier.audioTimingActive(seen.playing,false,seen.progressAt,System.currentTimeMillis()))
                                seen.timing.observeAudio(audio, System.currentTimeMillis());
                            corroborate(seen,id);
                        });
                    }
                });
                seen.player.playRemote(client,station[2],target,false);
                seen.player.setVolume(0f);
                discovery.select(station[2],"automatic","",true);
            });
            long started = SystemClock.elapsedRealtime();
            while (SystemClock.elapsedRealtime() - started < 22_000) {
                SystemClock.sleep(1000);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    try {
                        java.lang.reflect.Field field=ExoPlayerWrapper.class.getDeclaredField("player");
                        field.setAccessible(true);
                        androidx.media3.exoplayer.ExoPlayer player=(androidx.media3.exoplayer.ExoPlayer)field.get(seen.player);
                        if(player!=null && player.isPlaying()) seen.maxPosition=Math.max(seen.maxPosition,player.getCurrentPosition());
                    } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                });
            }
            discovery.close();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                seen.running=false;
                seen.player.stop();
                seen.session.release();
            });
            JSONObject row = new JSONObject().put("station",station[0]).put("family",station[1])
                    .put("stream",station[2]).put("played_position_ms",seen.maxPosition)
                    .put("audio_started",seen.maxPosition>1000).put("player_errors",seen.errors)
                    .put("native_title",seen.nativeTitle).put("native_artist",seen.nativeArtist)
                    .put("external_candidate_received",seen.externalMatched)
                    .put("external_title",seen.externalTitle).put("external_artist",seen.externalArtist)
                    .put("source_event_stamp",seen.sourceStamp).put("requires_audio_identity",seen.requiresAudioIdentity)
                    .put("external_audio_corroborated_and_session_published",seen.externalVerified)
                    .put("stable_delay_ms",seen.timing.stableDelayMillis());
            if(seen.maxPosition>1000) audioSuccesses++;
            rows.put(row);
            try(FileOutputStream out=new FileOutputStream(new File(artifactsContext.getCacheDir(),"metadata-coverage.json"))) {
                out.write(rows.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            Bundle progress=new Bundle();progress.putString("stream",row.toString()+"\n");
            InstrumentationRegistry.getInstrumentation().sendStatus(0,progress);
        }
        assertTrue("At least one real audio stream must render; empty coverage is not a pass",audioSuccesses>0);
    }

    private static NormalizedTrackMetadata normalize(String artist,String title,String station,
                                                      MetadataSource source,long stamp,TrackFreshness freshness) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder().stationId(station)
                .stationName(station).album(station).rawArtist(artist).rawTitle(title)
                .source(source).eventStamp(stamp).freshness(freshness));
    }
    private static void corroborate(Observation seen,String station) {
        DiscoveryTrack track=seen.external;
        long now=System.currentTimeMillis();
        if (!ExternalTimingVerifier.audioTimingActive(seen.playing,false,seen.progressAt,now)
                || track==null || !track.fresh(now))return;
        NormalizedTrackMetadata external=normalize(track.artist,track.title,station,MetadataSource.DISCOVERY,
                track.stamp,track.freshnessAt(now));
        if (!seen.timing.verify(external,now,track.bindingKey)
                || (track.requiresAudioIdentity && !seen.timing.proxyIdentityCorroborated()))return;
        NormalizedTrackMetadata verified=external.withFreshness(TrackFreshness.VERIFIED);
        seen.expectedTitle=verified.getSongTitle();
        seen.expectedArtist=verified.getSongArtist();
        seen.session.setMetadata(MediaMetadataFactory.toMediaMetadataCompat(MediaMetadataFactory.buildMediaMetadata(verified),null));
    }
}
