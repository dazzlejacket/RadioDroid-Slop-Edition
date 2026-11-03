package net.programmierecke.radiodroid2.players.exoplayer;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Collects the numbers that say how a playback went.
 *
 * <p>The numbers answer the questions that come up when a stream does not
 * sound right:</p>
 *
 * <ul>
 *     <li>How long did the connection take, and how long did the first audio
 *         take?</li>
 *     <li>How often did the player buffer, how long in total, and how long was
 *         the longest buffer?</li>
 *     <li>Did the playback end without being asked to?</li>
 *     <li>What kind of failure was it: the transport, the extractor or the
 *         decoder?</li>
 *     <li>How often was the stream opened again, and how long did it take
 *         until the audio was audible again?</li>
 *     <li>How much of the time did the playback position really move?</li>
 * </ul>
 *
 * <p>READY is a state, not proof of audio. The renderer callback confirms
 * first playout; periodic media-position samples measure progress separately
 * from time spent in the playing state. Neither proves acoustic output.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the numbers
 * can be checked in a unit test.</p>
 */
public final class PlaybackMetrics {

    /** The kind of a failure. */
    public enum ErrorKind {
        /** The connection failed: no data, a timeout, a refused socket. */
        TRANSPORT,
        /** The extractor failed: the bytes were not a stream that could be read. */
        EXTRACTOR,
        /** The decoder failed: the stream was read, but the samples were not playable. */
        DECODER,
        /** Something else. */
        OTHER,
        /** The sink detected a timestamp jump; keep it distinct from codec failure. */
        TIMESTAMP_DISCONTINUITY
    }

    private long startedAtMillis = -1;
    private long firstAudioAtMillis = -1;
    private long lastPositionAtMillis = -1;
    private long lastPositionValue = -1;

    private int bufferingEvents;
    private long bufferingStartedAtMillis = -1;
    private long totalBufferingMillis;
    private long longestBufferingMillis;

    private int transportErrors;
    private int extractorErrors;
    private int decoderErrors;
    private int otherErrors;
    private int timestampDiscontinuities;

    private int reconnectAttempts;
    private int reconnectSuccesses;
    private boolean reconnectPending;

    private long lastFailureAtMillis = -1;
    private long recoveryMillis = -1;

    private int stalls;
    private long longestStallMillis;

    private int playbackLoops;

    private int unexpectedStops;

    private long bytesRead;
    private long audibleMillis;
    private long renderedProgressMillis;
    private long sampledAtMillis = -1;
    private long sampledPositionMillis = -1;
    private boolean sampledPlaying;
    private int audioUnderruns;

    /** When the player started to play the last time. */
    private long playingSinceMillis = -1;

    /** The last position the player reported. */
    private long lastKnownPositionMillis = -1;

    /** The number of times the position of the live stream jumped. */
    private int positionJumps;

    /** The biggest jump of the position. */
    private long longestPositionJumpMillis;

    /** A jump of the position that is bigger than this is not a normal step. */
    private static final long POSITION_JUMP_MILLIS = 1_000L;

    /**
     * A new stream starts. Everything that was counted before belongs to the
     * previous stream.
     */
    public void onStreamStarted(long nowMillis) {
        startedAtMillis = nowMillis;
        firstAudioAtMillis = -1;
        lastPositionAtMillis = -1;
        lastPositionValue = -1;
        bufferingEvents = 0;
        bufferingStartedAtMillis = -1;
        totalBufferingMillis = 0;
        longestBufferingMillis = 0;
        transportErrors = 0;
        extractorErrors = 0;
        decoderErrors = 0;
        otherErrors = 0;
        timestampDiscontinuities = 0;
        reconnectAttempts = 0;
        reconnectSuccesses = 0;
        reconnectPending = false;
        lastFailureAtMillis = -1;
        recoveryMillis = -1;
        stalls = 0;
        longestStallMillis = 0;
        unexpectedStops = 0;
        bytesRead = 0;
        audibleMillis = 0;
        renderedProgressMillis = 0;
        sampledAtMillis = -1;
        sampledPositionMillis = -1;
        sampledPlaying = false;
        audioUnderruns = 0;
        playingSinceMillis = -1;
        lastKnownPositionMillis = -1;
        positionJumps = 0;
        longestPositionJumpMillis = 0;
    }

    /**
     * The player delivered the first audio.
     */
    public void onFirstAudio(long nowMillis) {
        if (firstAudioAtMillis < 0) {
            firstAudioAtMillis = nowMillis;
        }
    }

    /**
     * The player went into the buffering state.
     */
    public void onBufferingStarted(long nowMillis) {
        if (bufferingStartedAtMillis < 0) {
            bufferingStartedAtMillis = nowMillis;
            bufferingEvents++;
        }
    }

    /**
     * The player left the buffering state.
     */
    public void onBufferingEnded(long nowMillis) {
        if (bufferingStartedAtMillis < 0) {
            return;
        }
        long duration = Math.max(0, nowMillis - bufferingStartedAtMillis);
        totalBufferingMillis += duration;
        longestBufferingMillis = Math.max(longestBufferingMillis, duration);
        bufferingStartedAtMillis = -1;
    }

    /**
     * A failure of the stream.
     */
    public void onError(long nowMillis, ErrorKind kind) {
        switch (kind) {
            case TRANSPORT:
                transportErrors++;
                break;
            case EXTRACTOR:
                extractorErrors++;
                break;
            case DECODER:
                decoderErrors++;
                break;
            case TIMESTAMP_DISCONTINUITY:
                timestampDiscontinuities++;
                break;
            default:
                otherErrors++;
                break;
        }
        if (kind != ErrorKind.TIMESTAMP_DISCONTINUITY) {
            lastFailureAtMillis = nowMillis;
            recoveryMillis = -1;
        }
    }

    /**
     * The stream is opened again.
     */
    public void onReconnectAttempt(long nowMillis) {
        reconnectAttempts++;
        reconnectPending = true;
    }

    /**
     * The stream was opened again and the audio is playing again.
     */
    public void onReconnectSucceeded(long nowMillis) {
        if (reconnectPending) {
            reconnectSuccesses++;
            reconnectPending = false;
        }
        if (lastFailureAtMillis >= 0 && recoveryMillis < 0) {
            recoveryMillis = Math.max(0, nowMillis - lastFailureAtMillis);
        }
    }

    /**
     * The stream was silent for longer than the threshold allows.
     *
     * @param durationMillis how long the stream was silent.
     */
    public void onStall(long nowMillis, long durationMillis) {
        stalls++;
        longestStallMillis = Math.max(longestStallMillis, Math.max(0, durationMillis));
    }

    /**
     * The player went back to buffering again and again: the stream delivers
     * bytes that cannot be played.
     */
    public void onPlaybackLoop(long nowMillis) {
        playbackLoops++;
    }

    /**
     * The playback ended without the user asking for it.
     */
    public void onUnexpectedStop(long nowMillis) {
        unexpectedStops++;
    }

    /**
     * Bytes arrived from the stream.
     */
    public void onBytesRead(long count) {
        bytesRead += Math.max(0, count);
    }

    /**
     * The playback position advanced, so the player hands samples to the
     * audio output.
     *
     * <p>The position of a live stream is pinned to the live edge, so it does
     * not run smoothly but jumps when the buffer is filled again. The jumps
     * are therefore counted and not added up: they are a number of their
     * own.</p>
     *
     * @param nowMillis     the current time.
     * @param positionMillis the new position of the player.
     */
    public void onAudioAdvancing(long nowMillis, long positionMillis) {
        onFirstAudio(nowMillis);
        if (lastPositionValue >= 0) {
            long step = positionMillis - lastPositionValue;
            if (step > POSITION_JUMP_MILLIS) {
                positionJumps++;
                longestPositionJumpMillis = Math.max(longestPositionJumpMillis, step);
            }
        }
        if (lastPositionValue < 0 || positionMillis != lastPositionValue) {
            lastPositionValue = positionMillis;
        }
        lastPositionAtMillis = nowMillis;
        lastKnownPositionMillis = positionMillis;

        // Only an actual pending reopen may become a successful reconnect.
        if (reconnectPending || (lastFailureAtMillis >= 0 && recoveryMillis < 0)) {
            onReconnectSucceeded(nowMillis);
        }
    }

    /** Samples progressing media time separately from the player's reported state. */
    public void onPositionSample(long nowMillis, long positionMillis, boolean playing) {
        if (firstAudioAtMillis >= 0 && sampledPlaying && playing && sampledAtMillis >= 0
                && positionMillis >= sampledPositionMillis) {
            renderedProgressMillis += Math.min(Math.max(0, nowMillis - sampledAtMillis),
                    positionMillis - sampledPositionMillis);
        }
        sampledAtMillis = nowMillis;
        sampledPositionMillis = positionMillis;
        sampledPlaying = playing;
        lastKnownPositionMillis = positionMillis;
    }

    public void onAudioUnderrun() { audioUnderruns++; }

    /**
     * The player changed between playing and not playing.
     *
     * <p>This measures reported playing-state time only: the player
     * is in the ready state and wants to play, so the audio is handed to the
     * output. The position of a live stream cannot be used for it, because
     * the position of a live stream jumps instead of running.</p>
     *
     * @param nowMillis the current time.
     * @param playing   true when the player is ready and wants to play.
     */
    public void onPlayingStateChanged(long nowMillis, boolean playing) {
        if (playing) {
            if (playingSinceMillis < 0) {
                playingSinceMillis = nowMillis;
            }
        } else if (playingSinceMillis >= 0) {
            audibleMillis += Math.max(0, nowMillis - playingSinceMillis);
            playingSinceMillis = -1;
        }
    }

    /**
     * The time from the start of the stream to the first audio.
     *
     * @return the milliseconds, or -1 when there was no audio at all.
     */
    public long getTimeToFirstAudioMillis() {
        if (startedAtMillis < 0 || firstAudioAtMillis < 0) {
            return -1;
        }
        return Math.max(0, firstAudioAtMillis - startedAtMillis);
    }

    /**
     * The time spent in the reported playing state; not proof of rendered audio.
     *
     * @param nowMillis the current time. A running interval of playing is
     *                   added, so that the number is right even when the
     *                   player did not change its state since the last
     *                   report.
     */
    public long getPlayingStateMillis(long nowMillis) {
        long running = playingSinceMillis >= 0 ? Math.max(0, nowMillis - playingSinceMillis) : 0;
        return audibleMillis + running;
    }

    /**
     * The number of times the player went into the buffering state.
     */
    public int getBufferingEvents() {
        return bufferingEvents;
    }

    /**
     * The time the player spent buffering.
     */
    public long getTotalBufferingMillis() {
        return totalBufferingMillis;
    }

    /**
     * The longest time the player spent buffering.
     */
    public long getLongestBufferingMillis() {
        return longestBufferingMillis;
    }

    /**
     * The number of failures of the stream.
     */
    public int getErrorCount() {
        return transportErrors + extractorErrors + decoderErrors + otherErrors + timestampDiscontinuities;
    }

    /**
     * The number of times the stream was opened again.
     */
    public int getReconnectAttempts() {
        return reconnectAttempts;
    }

    /**
     * The time from a failure to the moment the audio played again.
     *
     * @return the milliseconds, or -1 when there was no failure.
     */
    public long getRecoveryMillis() {
        return recoveryMillis;
    }

    /**
     * The number of times the stream was silent for too long.
     */
    public int getStalls() {
        return stalls;
    }

    /**
     * The longest time the stream was silent.
     */
    public long getLongestStallMillis() {
        return longestStallMillis;
    }

    /**
     * The number of times the playback ended without the user asking for it.
     */
    public int getUnexpectedStops() {
        return unexpectedStops;
    }

    /**
     * The number of bytes that arrived from the stream.
     */
    public long getBytesRead() {
        return bytesRead;
    }

    /**
     * The numbers of the playback, ready to be written into the log.
     *
     * @param nowMillis the current time, so that the duration of the stream
     *                   can be calculated without a clock inside the class.
     */
    public Map<String, Object> asMap(long nowMillis) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("duration_ms", durationMillis(nowMillis));
        values.put("first_audio_ms", getTimeToFirstAudioMillis());
        values.put("playing_state_ms", getPlayingStateMillis(nowMillis));
        values.put("rendered_progress_ms", renderedProgressMillis);
        values.put("audio_underruns", audioUnderruns);
        values.put("buffering_events", bufferingEvents);
        values.put("buffering_total_ms", totalBufferingMillis + (bufferingStartedAtMillis < 0 ? 0 : Math.max(0, nowMillis - bufferingStartedAtMillis)));
        values.put("buffering_longest_ms", Math.max(longestBufferingMillis, bufferingStartedAtMillis < 0 ? 0 : Math.max(0, nowMillis - bufferingStartedAtMillis)));
        values.put("errors", getErrorCount());
        values.put("transport_errors", transportErrors);
        values.put("extractor_errors", extractorErrors);
        values.put("decoder_errors", decoderErrors);
        values.put("timestamp_discontinuities", timestampDiscontinuities);
        values.put("reconnects", reconnectAttempts);
        values.put("reconnect_successes", reconnectSuccesses);
        values.put("recovery_ms", recoveryMillis);
        values.put("stalls", stalls);
        values.put("longest_stall_ms", longestStallMillis);
        values.put("playback_loops", playbackLoops);
        values.put("unexpected_stops", unexpectedStops);
        values.put("bytes", bytesRead);
        values.put("position_ms", lastKnownPositionMillis);
        values.put("position_jumps", positionJumps);
        values.put("longest_position_jump_ms", longestPositionJumpMillis);
        return values;
    }

    /**
     * The time the stream has been running.
     */
    private long durationMillis(long nowMillis) {
        if (startedAtMillis < 0) {
            return 0;
        }
        return Math.max(0, nowMillis - startedAtMillis);
    }
}
