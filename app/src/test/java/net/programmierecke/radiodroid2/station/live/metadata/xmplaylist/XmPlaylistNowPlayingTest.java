package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The lookup of the track that plays right now.
 */
class XmPlaylistNowPlayingTest {

    private static final String ID_HITS_1 = "194adbca-34d6-cb94-b153-3488ee563308";

    /**
     * The service, without a network.
     */
    private static final class FakeSource implements XmPlaylistNowPlaying.Source {

        final List<XmPlaylistChannel> channels = new ArrayList<>();
        final List<XmPlaylistTrack> tracks = new ArrayList<>();
        int channelCalls;
        int trackCalls;
        boolean channelFails;
        int trackStatus = 200;

        @NonNull
        @Override
        public XmPlaylistClient.ChannelListResult fetchChannels() {
            channelCalls++;
            if (channelFails) {
                return new XmPlaylistClient.ChannelListResult(false, false, 500, null);
            }
            return new XmPlaylistClient.ChannelListResult(true, false, 200, channels);
        }

        @NonNull
        @Override
        public XmPlaylistClient.TrackListResult fetchTracks(@NonNull String deeplink) {
            trackCalls++;
            if (trackStatus == 404) {
                return new XmPlaylistClient.TrackListResult(false, true, 404, null);
            }
            if (trackStatus != 200) {
                return new XmPlaylistClient.TrackListResult(false, false, trackStatus, null);
            }
            return new XmPlaylistClient.TrackListResult(true, false, 200, tracks);
        }
    }

    /**
     * The thread of the work, which only runs when the test says so.
     */
    private static final class QueuedExecutor implements Executor {

        private final List<Runnable> tasks = new ArrayList<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        boolean hasTask() {
            return !tasks.isEmpty();
        }

        void runNext() {
            tasks.remove(0).run();
        }
    }

    /**
     * The one that is told about the track and the channel.
     */
    private static final class RecordingListener implements XmPlaylistNowPlaying.Listener {

        final List<String> resolvedIds = new ArrayList<>();
        final List<String> resolvedDeeplinks = new ArrayList<>();
        final List<Boolean> resolvedCertain = new ArrayList<>();
        final List<XmPlaylistTrack> tracks = new ArrayList<>();

        @Override
        public void onNowPlaying(@NonNull XmPlaylistTrack track, @NonNull XmPlaylistChannel channel) {
            tracks.add(track);
        }

        @Override
        public void onChannelResolved(@NonNull XmPlaylistChannel channel, boolean certain) {
            resolvedIds.add(channel.id);
            resolvedDeeplinks.add(channel.deeplink);
            resolvedCertain.add(certain);
        }
    }

    private static DataRadioStation station(String name) {
        DataRadioStation station = new DataRadioStation();
        station.Name = name;
        return station;
    }

    private static FakeSource sourceWithOneChannel() {
        FakeSource source = new FakeSource();
        source.channels.add(new XmPlaylistChannel(ID_HITS_1, "SiriusXM Hits 1", "2",
                "siriusxmhits1", Collections.emptyList(), "", ""));
        return source;
    }

    @Test
    void theChannelIsFoundAndReported() {
        FakeSource source = sourceWithOneChannel();
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));
        executor.runNext();

        assertNotNull(nowPlaying.getCurrentChannel());
        assertEquals("SiriusXM Hits 1", nowPlaying.getCurrentChannel().name);
        assertEquals(1, listener.resolvedIds.size());
        assertEquals(ID_HITS_1, listener.resolvedIds.get(0));
        assertEquals("siriusxmhits1", listener.resolvedDeeplinks.get(0));
    }

    @Test
    void theAnswerOfTheStationBeforeIsDropped() {
        FakeSource source = sourceWithOneChannel();
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        // The first station is looked up, but before the answer arrives
        // another station plays.
        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));
        nowPlaying.onStationChanged(station("BBC Radio 4"));

        executor.runNext();

        assertNull(nowPlaying.getCurrentChannel());
        assertTrue(listener.resolvedIds.isEmpty());
        assertTrue(listener.tracks.isEmpty());
    }

    @Test
    void aStationThatIsNotAChannelIsNotSentToTheService() {
        FakeSource source = sourceWithOneChannel();
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        nowPlaying.onStationChanged(station("BBC Radio 4"));

        assertFalse(executor.hasTask());
        assertEquals(0, source.channelCalls);
        assertNull(nowPlaying.getCurrentChannel());
    }

    @Test
    void aChannelThatTheServiceDoesNotKnowIsNotAskedForAgain() {
        FakeSource source = sourceWithOneChannel();
        source.trackStatus = 404;
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));
        executor.runNext();

        nowPlaying.poll();
        executor.runNext();
        assertEquals(1, source.trackCalls);

        // The service does not know the channel, so it is not asked again.
        nowPlaying.poll();
        assertFalse(executor.hasTask());
        assertEquals(1, source.trackCalls);
    }

    @Test
    void aFailingServiceIsGivenSomeRest() {
        FakeSource source = sourceWithOneChannel();
        source.trackStatus = 500;
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));
        executor.runNext();

        nowPlaying.poll();
        executor.runNext();
        assertEquals(1, source.trackCalls);

        // The service failed, so it is not asked again right now.
        nowPlaying.poll();
        assertFalse(executor.hasTask());
        assertEquals(1, source.trackCalls);
    }

    @Test
    void theTimeBetweenTheTriesGrowsWithEveryFailure() {
        assertEquals(30_000L, XmPlaylistNowPlaying.backoffDelay(0));
        assertEquals(30_000L, XmPlaylistNowPlaying.backoffDelay(1));
        assertEquals(60_000L, XmPlaylistNowPlaying.backoffDelay(2));
        assertEquals(120_000L, XmPlaylistNowPlaying.backoffDelay(3));
        assertEquals(240_000L, XmPlaylistNowPlaying.backoffDelay(4));
        assertEquals(300_000L, XmPlaylistNowPlaying.backoffDelay(5));
        assertEquals(300_000L, XmPlaylistNowPlaying.backoffDelay(20));
    }

    @Test
    void theTrackThatPlaysIsReported() {
        FakeSource source = sourceWithOneChannel();
        source.tracks.add(new XmPlaylistTrack("Pump It Up",
                Collections.singletonList("Endor"), System.currentTimeMillis(), ""));
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);
        nowPlaying.setEnabled(true);

        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));
        executor.runNext();

        nowPlaying.poll();
        executor.runNext();

        assertEquals(1, listener.tracks.size());
        assertEquals("Pump It Up", listener.tracks.get(0).title);
    }

    @Test
    void nothingIsAskedForWhenTheLookupIsSwitchedOff() {
        FakeSource source = sourceWithOneChannel();
        QueuedExecutor executor = new QueuedExecutor();
        RecordingListener listener = new RecordingListener();
        XmPlaylistNowPlaying nowPlaying = new XmPlaylistNowPlaying(source, executor, listener);

        nowPlaying.onStationChanged(station("SiriusXM Hits 1"));

        assertFalse(executor.hasTask());
        assertFalse(nowPlaying.isEnabled());
    }
}
