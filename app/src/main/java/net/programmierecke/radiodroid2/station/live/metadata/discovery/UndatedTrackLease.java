package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.LinkedHashMap;
import java.util.Map;

/** An undated title is UNKNOWN, never a fabricated timestamp. Frozen titles stop displaying. */
public final class UndatedTrackLease {
    private static final class Seen {
        final String content;
        final long since;
        Seen(String content, long since) { this.content = content; this.since = since; }
    }
    private final Map<String, Seen> entries = new LinkedHashMap<>();

    public boolean accept(String source, DiscoveryTrack track, long elapsedMillis) {
        if (track.stamp != 0) return true;
        String content = track.artist + "\0" + track.title;
        Seen seen = entries.get(source);
        if (seen == null || !seen.content.equals(content)) {
            if (entries.size() >= 64) entries.remove(entries.keySet().iterator().next());
            entries.put(source, new Seen(content, elapsedMillis));
            return true;
        }
        return elapsedMillis >= seen.since && elapsedMillis - seen.since <= 360_000;
    }
}
