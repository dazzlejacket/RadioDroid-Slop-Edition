package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lines up the songs of an outside platform with the song changes that were
 * seen in the audio, and says how far the platform is ahead of this player.
 *
 * <p>The platform says "this song started at ten past four". The player says
 * "the audio changed its song when I was at position ninety four seconds".
 * Neither of the two says anything about the other one, but the distance
 * between the two is the same for every song of the same station, because the
 * delay of a station does not change from one song to the next. So the delay
 * can be measured: the value that explains the most song changes is the delay
 * of this station.</p>
 *
 * <p>A delay that is only measured once is a guess. It is only accepted when
 * at least three different songs of the platform and three different song
 * changes of the audio agree on it, and when they agree closely.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class ExternalTimelineAligner {

    /** How many song changes have to agree before a delay is accepted. */
    public static final int MIN_MATCHES = 3;

    /** The largest distance between two agreeing delays, in milliseconds. */
    public static final long DEFAULT_TOLERANCE_MS = 2000;

    /**
     * The delay of the station: the platform is this many milliseconds ahead
     * of the audio of this player.
     */
    public static final class Alignment {
        public final long offsetMillis;
        public final int matches;
        public final long spreadMillis;

        Alignment(long offsetMillis, int matches, long spreadMillis) {
            this.offsetMillis = offsetMillis;
            this.matches = matches;
            this.spreadMillis = spreadMillis;
        }

        /**
         * Whether the delay is good enough to prove that a song plays now.
         */
        public boolean isReliable() {
            return matches >= MIN_MATCHES;
        }
    }

    private ExternalTimelineAligner() {
    }

    /**
     * Counts one more time that a key was seen.
     *
     * <p>The map of the count is written by hand, because the methods of
     * {@code Map} that do this need a newer platform than the app supports.</p>
     */
    private static void count(Map<String, Integer> counts, String key) {
        Integer value = counts.get(key);
        counts.put(key, value == null ? 1 : value + 1);
    }

    /**
     * Counts one more time that a place in the audio was seen.
     */
    private static void count(Map<Integer, Integer> counts, int key) {
        Integer value = counts.get(key);
        counts.put(key, value == null ? 1 : value + 1);
    }

    /**
     * Measures the delay of the station.
     *
     * @param timeline            the songs the platform named
     * @param audioPositions      the positions in the audio at which the song changed, in milliseconds
     * @param playbackStartEpoch  the wall clock time at which the audio of this player started
     * @param toleranceMillis     how closely the delays have to agree
     * @return the delay, or an empty result when the evidence is too weak
     */
    public static Alignment fit(List<ExternalSongTimeline.Entry> timeline,
                                List<Long> audioPositions,
                                long playbackStartEpoch,
                                long toleranceMillis) {
        long tolerance = toleranceMillis > 0 ? toleranceMillis : DEFAULT_TOLERANCE_MS;
        if (timeline == null || audioPositions == null || playbackStartEpoch <= 0
                || timeline.isEmpty() || audioPositions.size() < MIN_MATCHES) {
            return new Alignment(0, 0, Long.MAX_VALUE);
        }
        // Every pair of a song of the platform and a song change of the audio
        // gives a possible delay. The pairs that belong together give the same
        // delay, so the delay with the most support is the delay of the station.
        Map<Long, List<double[]>> buckets = new HashMap<>();
        for (ExternalSongTimeline.Entry entry : timeline) {
            if (entry == null || entry.key.isEmpty() || !entry.hasExactStart()) {
                // Without an exact time the platform gives a bracket, and a
                // bracket cannot prove which song change belongs to it.
                continue;
            }
            for (int i = 0; i < audioPositions.size(); i++) {
                long position = audioPositions.get(i);
                long offset = entry.exactStart - playbackStartEpoch - position;
                long bucket = Math.round(offset / (double) tolerance);
                List<double[]> pairs = buckets.get(bucket);
                if (pairs == null) {
                    pairs = new ArrayList<>();
                    buckets.put(bucket, pairs);
                }
                pairs.add(new double[] {offset, entry.key.hashCode(), i});
            }
        }
        long bestBucket = 0;
        int bestSupport = 0;
        long bestSpread = Long.MAX_VALUE;
        for (Map.Entry<Long, List<double[]>> bucket : buckets.entrySet()) {
            List<double[]> pairs = bucket.getValue();
            Map<String, Integer> songs = new HashMap<>();
            Map<Integer, Integer> positions = new HashMap<>();
            long low = Long.MAX_VALUE;
            long high = Long.MIN_VALUE;
            for (double[] pair : pairs) {
                count(songs, String.valueOf((long) pair[1]));
                count(positions, (int) pair[2]);
                long offset = (long) pair[0];
                low = Math.min(low, offset);
                high = Math.max(high, offset);
            }
            int distinctSongs = 0;
            for (int count : songs.values()) {
                if (count == 1) {
                    distinctSongs++;
                }
            }            int distinctPositions = 0;
            for (int count : positions.values()) {
                if (count == 1) {
                    distinctPositions++;
                }
            }
            long spread = high - low;
            if (distinctSongs > bestSupport
                    || (distinctSongs == bestSupport && distinctPositions > 0 && spread < bestSpread)) {
                bestSupport = distinctSongs;
                bestBucket = bucket.getKey();
                bestSpread = spread;
            }
        }
        if (bestSupport < MIN_MATCHES) {
            return new Alignment(0, bestSupport, bestSpread);
        }
        // The delay of the bucket is the middle of the bucket, and the spread
        // of the pairs tells how closely the songs agree on it.
        long offset = bestBucket * tolerance;
        List<double[]> pairs = buckets.get(bestBucket);
        long low = Long.MAX_VALUE;
        long high = Long.MIN_VALUE;
        for (double[] pair : pairs) {
            long value = (long) pair[0];
            low = Math.min(low, value);
            high = Math.max(high, value);
        }
        long spread = high - low;
        if (spread > tolerance) {
            return new Alignment(0, bestSupport, spread);
        }
        return new Alignment(offset, bestSupport, spread);
    }

    /**
     * Whether a song of the platform is the song that plays now.
     *
     * <p>The song has to be the one the platform names, and the moment it
     * started has to fall on the delay that the station has shown. A song
     * that started outside the interval of the current playback is not the
     * song that plays now, however fresh the record is.</p>
     *
     * @param exactStart the exact time the platform gave for the start of the song
     * @param alignment  the measured delay of the station
     * @param now        the current time
     */
    public static boolean isCurrentSong(long exactStart, Alignment alignment, long now) {
        if (alignment == null || !alignment.isReliable() || exactStart <= 0) {
            return false;
        }
        long elapsed = now - exactStart;
        // The song has to have started already and may not have ended yet.
        return elapsed >= -toleranceOf(alignment) && elapsed <= MAX_SONG_AGE_MS;
    }

    private static long toleranceOf(Alignment alignment) {
        return alignment.spreadMillis > 0 ? alignment.spreadMillis : DEFAULT_TOLERANCE_MS;
    }

    /** A song that is older than this is not the song that plays now. */
    public static final long MAX_SONG_AGE_MS = 15 * 60 * 1000L;
}
