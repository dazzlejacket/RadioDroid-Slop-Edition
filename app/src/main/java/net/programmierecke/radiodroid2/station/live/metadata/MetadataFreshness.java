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

    /** A platform's current-song interval may cover a long song; never replace its event stamp. */
    public static TrackFreshness classify(long stamp, long now, long currentIntervalDeadline) {
        if (currentIntervalDeadline <= 0) return classify(stamp, now);
        return stamp > 0 && stamp <= now + 30_000 && now <= currentIntervalDeadline
                ? TrackFreshness.RECENT : TrackFreshness.STALE;
    }
}
