package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.LinkedHashMap;
import java.util.Map;

/** An undated title never receives a fabricated start timestamp. Frozen titles stop displaying. */
public final class UndatedTrackLease {
    private static final class Seen {
        final String content;
        final long since;
        Seen(String content, long since) { this.content = content; this.since = since; }
    }
    private final Map<String, Seen> entries = new LinkedHashMap<>();

    public boolean accept(String source, DiscoveryTrack track, long elapsedMillis) {
        if (track.stamp != 0) return true;
        // A station-owned structured now-playing answer repeats the current
        // song for as long as that song is on air; that repetition is the
        // answer itself, not a frozen undated title.
        if (track.authoritativeNowPlaying) return true;
        // A countdown published by the platform is evidence of its own. The
        // anti-frozen-title lease is only for undated answers that carry no
        // end of the current song at all.
        if (track.hasCurrentIntervalDeadline()) return true;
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
