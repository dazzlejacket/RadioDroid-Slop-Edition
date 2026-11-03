package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks the numbers of a playback.
 *
 * <p>The numbers are the evidence for the behaviour of the player, so they
 * have to be right.</p>
 */
class PlaybackMetricsTest {

    @Test
    @DisplayName("The time to the first audio is measured from the start of the stream")
    void timeToFirstAudio() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(1_000L);
        metrics.onFirstAudio(3_500L);

        assertEquals(2_500L, metrics.getTimeToFirstAudioMillis());
    }

    @Test
    @DisplayName("A stream without audio has no time to the first audio")
    void noFirstAudio() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(1_000L);

        assertEquals(-1L, metrics.getTimeToFirstAudioMillis());
    }

    @Test
    @DisplayName("Every buffer is counted, with its total and its longest")
    void bufferingIsCounted() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        metrics.onBufferingStarted(1_000L);
        metrics.onBufferingEnded(3_000L);
        metrics.onBufferingStarted(10_000L);
        metrics.onBufferingEnded(11_500L);

        assertEquals(2, metrics.getBufferingEvents());
        assertEquals(3_500L, metrics.getTotalBufferingMillis());
        assertEquals(2_000L, metrics.getLongestBufferingMillis());
    }

    @Test
    @DisplayName("A buffer that is still running is not counted twice")
    void bufferingIsNotCountedTwice() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        metrics.onBufferingStarted(1_000L);
        metrics.onBufferingStarted(1_100L);
        metrics.onBufferingEnded(3_000L);

        assertEquals(1, metrics.getBufferingEvents());
        assertEquals(2_000L, metrics.getTotalBufferingMillis());
    }

    @Test
    @DisplayName("The kinds of a failure are counted apart")
    void errorsAreCountedByKind() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        metrics.onError(1_000L, PlaybackMetrics.ErrorKind.TRANSPORT);
        metrics.onError(2_000L, PlaybackMetrics.ErrorKind.TRANSPORT);
        metrics.onError(3_000L, PlaybackMetrics.ErrorKind.EXTRACTOR);
        metrics.onError(4_000L, PlaybackMetrics.ErrorKind.DECODER);

        assertEquals(4, metrics.getErrorCount());
        assertEquals(2, metrics.asMap(5_000L).get("transport_errors"));
        assertEquals(1, metrics.asMap(5_000L).get("extractor_errors"));
        assertEquals(1, metrics.asMap(5_000L).get("decoder_errors"));
    }

    @Test
    @DisplayName("The time from a failure to the audio that plays again is measured")
    void recoveryTimeIsMeasured() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        metrics.onError(5_000L, PlaybackMetrics.ErrorKind.TRANSPORT);
        metrics.onAudioAdvancing(9_000L, 1_000L);

        assertEquals(4_000L, metrics.getRecoveryMillis());
    }

    @Test
    @DisplayName("Reported playing-state duration is distinct from rendered progress")
    void audibleTimeIsMeasured() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        // The player is ready and plays from t=1000 to t=5000, buffers for
        // two seconds and plays again until t=9000.
        metrics.onPlayingStateChanged(1_000L, true);
        metrics.onPlayingStateChanged(5_000L, false);
        metrics.onPlayingStateChanged(7_000L, true);
        metrics.onPlayingStateChanged(9_000L, false);

        assertEquals(6_000L, metrics.getPlayingStateMillis(9_000L));
    }

    @Test
    @DisplayName("A running interval of playing is counted in the report")
    void aRunningIntervalIsCounted() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        // The player plays and does not change its state, so the interval is
        // still running when the numbers are written.
        metrics.onPlayingStateChanged(1_000L, true);

        assertEquals(4_000L, metrics.getPlayingStateMillis(5_000L));
        assertEquals(4_000L, metrics.asMap(5_000L).get("playing_state_ms"));
    }

    @Test
    @DisplayName("The jumps of the position of a live stream are counted")
    void positionJumpsAreCounted() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);

        // The position of a live stream is pinned to the live edge: it jumps
        // when the buffer is filled again.
        metrics.onAudioAdvancing(1_000L, 0L);
        metrics.onAudioAdvancing(2_000L, 12_512L);
        metrics.onAudioAdvancing(3_000L, 12_600L);

        assertEquals(1, metrics.asMap(4_000L).get("position_jumps"));
        assertEquals(12_512L, metrics.asMap(4_000L).get("longest_position_jump_ms"));
        assertEquals(12_600L, metrics.asMap(4_000L).get("position_ms"));
    }

    @Test
    @DisplayName("A new stream starts with empty numbers")
    void aNewStreamStartsEmpty() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);
        metrics.onBufferingStarted(1_000L);
        metrics.onBufferingEnded(2_000L);
        metrics.onError(3_000L, PlaybackMetrics.ErrorKind.TRANSPORT);

        metrics.onStreamStarted(10_000L);

        assertEquals(0, metrics.getBufferingEvents());
        assertEquals(0, metrics.getErrorCount());
        assertEquals(0L, metrics.getTotalBufferingMillis());
    }

    @Test
    @DisplayName("The numbers of a stream are written down for the log")
    void theNumbersAreComplete() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0L);
        metrics.onFirstAudio(1_200L);
        metrics.onBufferingStarted(2_000L);
        metrics.onBufferingEnded(3_000L);
        metrics.onReconnectAttempt(4_000L);
        metrics.onReconnectSucceeded(5_000L);
        metrics.onStall(6_000L, 1_500L);
        metrics.onUnexpectedStop(7_000L);
        metrics.onBytesRead(12_345L);

        assertTrue(metrics.asMap(8_000L).containsKey("first_audio_ms"));
        assertEquals(1_200L, metrics.asMap(8_000L).get("first_audio_ms"));
        assertEquals(1, metrics.asMap(8_000L).get("buffering_events"));
        assertEquals(1_000L, metrics.asMap(8_000L).get("buffering_total_ms"));
        assertEquals(1, metrics.asMap(8_000L).get("reconnects"));
        assertEquals(1, metrics.asMap(8_000L).get("reconnect_successes"));
        assertEquals(1, metrics.asMap(8_000L).get("stalls"));
        assertEquals(1_500L, metrics.asMap(8_000L).get("longest_stall_ms"));
        assertEquals(1, metrics.asMap(8_000L).get("unexpected_stops"));
        assertEquals(12_345L, metrics.asMap(8_000L).get("bytes"));
        assertEquals(8_000L, metrics.asMap(8_000L).get("duration_ms"));
    }
    @Test void readyWithoutRendererOrPositionProgressIsNotAudioEvidence() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onPlayingStateChanged(0, true);
        metrics.onPositionSample(1000, 0, true);
        metrics.onPositionSample(5000, 0, true);
        assertEquals(-1L, metrics.getTimeToFirstAudioMillis());
        assertEquals(0L, metrics.asMap(5000).get("rendered_progress_ms"));
        assertEquals(5000L, metrics.asMap(5000).get("playing_state_ms"));
    }

    @Test void renderedProgressExcludesFrozenPositionAndDoesNotCountASeekAsHoursOfAudio() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onAudioAdvancing(1000, 0);
        metrics.onPositionSample(1000, 0, true);
        metrics.onPositionSample(2000, 1000, true);
        metrics.onPositionSample(3000, 1000, true);
        metrics.onPositionSample(4000, 3600000, true);
        assertEquals(2000L, metrics.asMap(4000).get("rendered_progress_ms"));
    }

    @Test void underrunsAreNotDecoderFailuresAndOpenBuffersAreIncluded() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onAudioUnderrun();
        metrics.onBufferingStarted(1000);
        assertEquals(1, metrics.asMap(4000).get("audio_underruns"));
        assertEquals(0, metrics.asMap(4000).get("decoder_errors"));
        assertEquals(3000L, metrics.asMap(4000).get("buffering_total_ms"));
    }

    @Test void timestampJumpsRemainErrorsWithoutBeingMisreportedAsCodecFailures() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onError(1000, PlaybackMetrics.ErrorKind.TIMESTAMP_DISCONTINUITY);
        assertEquals(1, metrics.getErrorCount());
        assertEquals(1, metrics.asMap(1000).get("timestamp_discontinuities"));
        assertEquals(0, metrics.asMap(1000).get("decoder_errors"));
    }

    @Test void resumingAfterATimestampJumpDoesNotInventAReconnect() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onAudioAdvancing(1000, 0);
        metrics.onError(2000, PlaybackMetrics.ErrorKind.TIMESTAMP_DISCONTINUITY);
        metrics.onAudioAdvancing(3000, 2000);
        assertEquals(0, metrics.asMap(3000).get("reconnect_successes"));
        assertEquals(-1L, metrics.getRecoveryMillis());
        assertEquals(1, metrics.getErrorCount());
    }

    @Test void aRecoveryIsOnlyCountedAsAReconnectWhenAnAttemptWasActuallyMade() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onError(1000, PlaybackMetrics.ErrorKind.TRANSPORT);
        metrics.onAudioAdvancing(2000, 0);
        assertEquals(1000L, metrics.getRecoveryMillis());
        assertEquals(0, metrics.asMap(2000).get("reconnect_successes"));
        metrics.onError(3000, PlaybackMetrics.ErrorKind.TRANSPORT);
        metrics.onReconnectAttempt(4000);
        metrics.onAudioAdvancing(5000, 1000);
        assertEquals(1, metrics.asMap(5000).get("reconnect_successes"));
    }

    @Test void theLoopsAreCountedOverTheWholeSessionOfTheStation() {
        PlaybackMetrics metrics = new PlaybackMetrics();
        metrics.onStreamStarted(0);
        metrics.onPlaybackLoop(1000);

        // The stream is opened again. The new stream starts with a clean slate,
        // but the number of the loops is not thrown away: it says how often
        // the station went back to buffering again and again.
        metrics.onStreamStarted(2000);
        metrics.onPlaybackLoop(3000);

        assertEquals(2, metrics.asMap(4000).get("playback_loops"));
        assertEquals(0, metrics.asMap(4000).get("buffering_events"));
    }

}
