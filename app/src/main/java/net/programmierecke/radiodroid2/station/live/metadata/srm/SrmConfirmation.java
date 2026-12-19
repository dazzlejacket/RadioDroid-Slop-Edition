package net.programmierecke.radiodroid2.station.live.metadata.srm;

import net.programmierecke.radiodroid2.station.live.metadata.SongIdentity;

/** Independent-window confirmation, based on Chocolate Egg Cream's confirmation design. */
public final class SrmConfirmation {
    public static final class Match {
        public final String id, artist, title;
        public final double offsetSeconds;

        public Match(String id, String artist, String title, double offsetSeconds) {
            this.id = id;
            this.artist = artist;
            this.title = title;
            this.offsetSeconds = offsetSeconds;
        }

        boolean same(Match other) {
            return other != null && id.equals(other.id)
                    && SongIdentity.key(title).equals(SongIdentity.key(other.title))
                    && SongIdentity.key(artist).equals(SongIdentity.key(other.artist));
        }
    }

    private Match candidate, published;
    private long candidateStart, lastEnd;
    private long lastId = -1;

    public Match observe(long id, long start, long end, Match match) {
        if (id <= lastId || start < lastEnd || end <= start) return null;
        long gap = start - lastEnd;
        lastId = id;
        lastEnd = end;
        if (match == null || match.same(published)) {
            candidate = null;
            return null;
        }
        if (match.same(candidate)) {
            double actual = match.offsetSeconds - candidate.offsetSeconds;
            double expected = (start - candidateStart) / 1000d;
            if (gap >= 8_000 && actual > 0 && Math.abs(actual - expected) <= 10d) {
                published = match;
                candidate = null;
                return match;
            }
        }
        candidate = match;
        candidateStart = start;
        return null;
    }
}
