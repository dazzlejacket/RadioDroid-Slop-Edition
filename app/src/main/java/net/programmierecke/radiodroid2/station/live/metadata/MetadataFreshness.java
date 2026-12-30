package net.programmierecke.radiodroid2.station.live.metadata;

/** Timestamp policy shared by external providers. A request time is never a song time. */
public final class MetadataFreshness {
    public static final long MAX_AGE_MS = 6 * 60 * 1000L;

    private MetadataFreshness() { }

    public static TrackFreshness classify(long stamp, long now) {
        if (stamp <= 0) return TrackFreshness.UNKNOWN;
        long age = now - stamp;
        if (age < -30_000 || age > MAX_AGE_MS) return TrackFreshness.STALE;
        return TrackFreshness.RECENT;
    }

    /**
     * A platform's current-song interval may cover a long song; never replace its event stamp.
     * An undated record may use the interval as well when the platform itself publishes the
     * remaining lifetime of the song. That end time is evidence from the platform, not a
     * fabricated start time: the event stamp stays 0.
     */
    public static TrackFreshness classify(long stamp, long now, long currentIntervalDeadline) {
        if (currentIntervalDeadline <= 0) return classify(stamp, now);
        if (now > currentIntervalDeadline) return TrackFreshness.STALE;
        if (stamp <= 0) return TrackFreshness.RECENT;
        return stamp <= now + 30_000 ? TrackFreshness.RECENT : TrackFreshness.STALE;
    }
}
