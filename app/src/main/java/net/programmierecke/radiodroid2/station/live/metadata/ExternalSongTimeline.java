package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.ArrayList;
import java.util.List;

/**
 * The songs of an outside platform, in the order in which the platform named
 * them, with the time at which each of them started.
 *
 * <p>The platform is not the audio. A platform says "this song started at
 * ten past four"; the audio that this player renders may reach the listener
 * seconds later, and the delay of one station is not the delay of another one.
 * The timeline keeps the two facts apart: the time the platform reported and
 * the moment the platform was asked. Only a platform that names the start
 * time exactly can be lined up with the audio later; a platform that only
 * says "this is the song now" gives a bracket, and a bracket that is wider
 * than the delay of the station cannot prove anything.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class ExternalSongTimeline {

    /**
     * One song of the platform.
     */
    public static final class Entry {
        /** The identity of the song: the artist and the title, in one key. */
        public final String key;
        /** The exact time the platform gave for the start of the song, 0 when it gave none. */
        public final long exactStart;
        /** The earliest time the song can have started. */
        public final long startFrom;
        /** The latest time the song can have started. */
        public final long startUntil;
        /** The time the platform was asked and named this song. */
        public final long seenAt;

        Entry(String key, long exactStart, long startFrom, long startUntil, long seenAt) {
            this.key = key;
            this.exactStart = exactStart;
            this.startFrom = startFrom;
            this.startUntil = startUntil;
            this.seenAt = seenAt;
        }

        /**
         * Whether the platform named the start of the song exactly.
         */
        public boolean hasExactStart() {
            return exactStart > 0;
        }

        /**
         * The time the song started, or the middle of the bracket when the
         * platform did not name a time.
         */
        public long bestStart() {
            if (exactStart > 0) {
                return exactStart;
            }
            if (startUntil <= startFrom) {
                return startFrom;
            }
            return startFrom + (startUntil - startFrom) / 2;
        }

        /**
         * How wide the bracket of the start is. A bracket of zero means the
         * platform named the time exactly.
         */
        public long uncertainty() {
            if (exactStart > 0) {
                return 0;
            }
            return Math.max(0, startUntil - startFrom);
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private String currentKey = "";
    private long lastSeenAt;
    private long currentExactStart;

    /**
     * Records that the platform names this song at this moment.
     *
     * @param key        the identity of the song
     * @param exactStart the exact time the platform gave for the start, 0 when it gave none
     * @param now        the moment the platform was asked
     */
    public void observe(String key, long exactStart, long now) {
        if (key == null || key.isEmpty()) {
            return;
        }
        if (key.equals(currentKey)) {
            lastSeenAt = now;
            if (exactStart > 0) {
                currentExactStart = exactStart;
                Entry last = entries.isEmpty() ? null : entries.get(entries.size() - 1);
                if (last != null) {
                    entries.set(entries.size() - 1,
                            new Entry(last.key, exactStart, last.startFrom, last.startUntil, last.seenAt));
                }
            }
            return;
        }
        if (!entries.isEmpty()) {
            Entry previous = entries.get(entries.size() - 1);
            entries.set(entries.size() - 1,
                    new Entry(previous.key, previous.exactStart, previous.startFrom, now, previous.seenAt));
        }
        long from = lastSeenAt > 0 ? lastSeenAt : now;
        if (entries.size() >= 16) {
            entries.remove(0);
        }
        entries.add(new Entry(key, exactStart, from, now, now));
        currentKey = key;
        currentExactStart = exactStart;
        lastSeenAt = now;
    }

    /**
     * The songs the platform named, oldest first.
     */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * The song the platform names now, empty when it named none.
     */
    public String currentKey() {
        return currentKey;
    }

    /**
     * The exact start time of the song the platform names now, 0 when the
     * platform gave none.
     */
    public long currentExactStart() {
        return currentExactStart;
    }

    public void reset() {
        entries.clear();
        currentKey = "";
        lastSeenAt = 0;
        currentExactStart = 0;
    }
}
