package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.annotation.NonNull;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The lookup of the track of a channel at the StellarTunerLog service.
 */
class StellarTunerNowPlayingTest {

    /** The work runs on the thread of the test, so that the test is simple. */
    private static final Executor DIRECT = Runnable::run;

    /** The stable number of the channel that the app keeps at a station. */
    private static final String GUID = "c9256031-1123-f35f-4d49-1ba4d5379258";

    /** The key that the service wants in its header. */
    private static final String API_KEY = "the-key-of-the-user";

    /**
     * The source that answers without a network.
     */
    private static final class FakeSource implements StellarTunerNowPlaying.Source {

        final List<String> keys = new ArrayList<>();
        int channelCalls;
        int trackCalls;
        int answerStatus;
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Collections.singletonList(
                new StellarTunerChannel("8205", GUID, "90s on 9", "90")));

        @NonNull
        @Override
        public StellarTunerClient.ChannelListResult fetchChannels(@NonNull String apiKey) {
            keys.add(apiKey);
            channelCalls++;
            if (answerStatus != 0) {
                return new StellarTunerClient.ChannelListResult(false,
                        answerStatus == 401 || answerStatus == 403,
                        answerStatus == 429, answerStatus, null);
            }
            List<StellarTunerChannel> channels = new ArrayList<>();
            channels.add(new StellarTunerChannel("key-" + GUID, GUID, "A Channel", "90"));
            channels.add(new StellarTunerChannel("key-second", "second-guid", "A Channel", "91"));
            return new StellarTunerClient.ChannelListResult(true, false, false, 200, channels);
        }

        @NonNull
        @Override
        public StellarTunerClient.NowPlayingResult fetchNowPlaying(@NonNull String apiKey) {
            keys.add(apiKey);
            trackCalls++;
            if (answerStatus != 0) {
                return new StellarTunerClient.NowPlayingResult(false,
                        answerStatus == 401 || answerStatus == 403,
                        answerStatus == 429, answerStatus, Collections.emptyMap(), 0L, 0);
            }
            Map<String, StellarTunerTrack> tracks = new HashMap<>();
            tracks.put("key-" + GUID, new StellarTunerTrack("key-" + GUID, "90s on 9", "90",
                    "Endor", "Pump It Up", "The Album", "Song"));
            return new StellarTunerClient.NowPlayingResult(true, false, false, 200, tracks,
                    System.currentTimeMillis(), 30);
        }
    }

    /**
     * The one that is told about the track.
     */
    private static final class RecordingListener implements StellarTunerNowPlaying.Listener {

        final List<StellarTunerTrack> tracks = new ArrayList<>();
        int authenticationFailures;

        @Override
        public void onNowPlaying(@NonNull StellarTunerTrack track) {
            tracks.add(track);
        }

        @Override
        public void onAuthenticationFailed() {
            authenticationFailures++;
        }
    }

    private static StellarTunerNowPlaying lookup(FakeSource source,
                                                 RecordingListener listener) {
        StellarTunerNowPlaying nowPlaying =
                new StellarTunerNowPlaying(source, DIRECT, listener, null);
        nowPlaying.setEnabled(true);
        nowPlaying.setApiKey(API_KEY);
        return nowPlaying;
    }

    @Test
    void theTrackIsFoundByTheStableNumberThatTheStationAlreadyHas() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll(GUID, "90");

        assertEquals(1, listener.tracks.size());
        StellarTunerTrack track = listener.tracks.get(0);
        assertEquals("Pump It Up", track.title);
        assertEquals("Endor", track.artist);
    }

    @Test
    void theKeyOfTheUserIsSentToTheService() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll(GUID, "90");

        assertEquals(2, source.keys.size());
        assertEquals(API_KEY, source.keys.get(0));
        assertEquals(API_KEY, source.keys.get(1));
    }

    @Test
    void theServiceIsNotAskedWithoutAKey() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying =
                new StellarTunerNowPlaying(source, DIRECT, listener, null);
        nowPlaying.setEnabled(true);

        nowPlaying.poll(GUID, "90");

        assertEquals(0, source.channelCalls);
        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void theServiceIsNotAskedWhenItIsSwitchedOff() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying =
                new StellarTunerNowPlaying(source, DIRECT, listener, null);
        nowPlaying.setApiKey(API_KEY);

        nowPlaying.poll(GUID, "90");

        assertEquals(0, source.channelCalls);
        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void theServiceIsNotAskedWhenNothingPlays() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll("", "");

        assertEquals(0, source.channelCalls);
        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void theListOfTheChannelsIsFetchedOnlyOnce() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");

        assertEquals(1, source.channelCalls);
    }

    @Test
    void theTracksAreNotFetchedAgainBeforeTheTimeOfTheService() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");

        // The service asks for the answer every thirty seconds, so a second
        // poll in the same moment uses the answer that is already there.
        assertEquals(1, source.trackCalls);
        assertEquals(2, listener.tracks.size());
    }

    @Test
    void theChannelIsFoundByItsNumberWhenTheStableNumberIsNotKnown() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll("", "90");

        assertEquals(1, listener.tracks.size());
    }

    @Test
    void aChannelThatTheServiceDoesNotKnowGivesNoTrack() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll("a-guid-that-is-not-known", "900");

        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void aKeyThatIsRefusedIsToldToTheListener() {
        FakeSource source = new FakeSource();
        source.answerStatus = 401;
        RecordingListener listener = new RecordingListener();

        lookup(source, listener).poll(GUID, "90");

        assertEquals(1, listener.authenticationFailures);
        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void theServiceIsNotAskedAgainDirectlyAfterAKeyWasRefused() {
        FakeSource source = new FakeSource();
        source.answerStatus = 401;
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");

        // A wrong key does not become right by trying again.
        assertEquals(1, source.channelCalls);
    }

    @Test
    void aCallThatFailedIsNotRepeatedAtOnce() {
        FakeSource source = new FakeSource();
        source.answerStatus = 500;
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");

        assertEquals(1, source.channelCalls);
    }

    @Test
    void tooManyCallsAreNotRepeatedAtOnce() {
        FakeSource source = new FakeSource();
        source.answerStatus = 429;
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.poll(GUID, "90");

        assertEquals(1, source.channelCalls);
    }

    @Test
    void aNewKeyMakesTheListOfTheChannelsBeFetchedAgain() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");
        nowPlaying.setApiKey("another-key-of-the-user");
        nowPlaying.poll(GUID, "90");

        assertEquals(2, source.channelCalls);
    }

    @Test
    void theTimeOfTheAnswerIsKept() {
        FakeSource source = new FakeSource();
        RecordingListener listener = new RecordingListener();
        StellarTunerNowPlaying nowPlaying = lookup(source, listener);

        nowPlaying.poll(GUID, "90");

        assertNotNull(nowPlaying.getTracksUpdated());
        assertTrue(nowPlaying.getTracksUpdated() > 0L);
    }
}
