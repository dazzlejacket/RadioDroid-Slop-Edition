package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.ProviderTrack;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

/** An exactly identified source record. Unknown audio delay is never promoted to VERIFIED. */
public final class DiscoveryTrack {
    /**
     * How long a song that a platform names as the current one may be shown.
     *
     * <p>The time a platform gives is the time the song started, and a song
     * can be longer than the six minutes that the age of a record allows. The
     * platform that names the song it is playing right now keeps naming it
     * until the song is over, so the record stays usable for the length of a
     * long song. The proof of the timing is what decides whether the song is
     * shown as the song that plays now, so this lease never turns a wrong
     * song into a proven one.</p>
     */
    public static final long CURRENT_SONG_LEASE_MS = 10 * 60 * 1000L;

    public final String artist, title;
    public final long stamp;
    public final boolean requiresAudioIdentity;
    private final long currentIntervalDeadline;
    public final String bindingKey;

    public DiscoveryTrack(String artist, String title, long stamp) {
        this(artist, title, stamp, false);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity) {
        this(artist, title, stamp, requiresAudioIdentity, 0);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                          long currentIntervalDeadline) {
        this(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline, "");
    }

    private DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                           long currentIntervalDeadline, String bindingKey) {
        this.artist = artist.trim();
        this.title = title.trim();
        this.stamp = stamp;
        this.requiresAudioIdentity = requiresAudioIdentity;
        this.currentIntervalDeadline = currentIntervalDeadline;
        this.bindingKey = bindingKey;
    }

    public DiscoveryTrack withBindingKey(String bindingKey) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline, bindingKey);
    }

    public boolean fresh(long now) {
        return !title.isEmpty() && !title.equalsIgnoreCase("null") && !title.equalsIgnoreCase("undefined")
                && title.indexOf('\n') < 0 && title.indexOf('\r') < 0
                && artist.indexOf('\n') < 0 && artist.indexOf('\r') < 0
                && title.length() <= 1024 && artist.length() <= 1024
                && (stamp == 0 || freshnessAt(now) == TrackFreshness.RECENT);
    }

    public TrackFreshness freshnessAt(long now) {
        return MetadataFreshness.classify(stamp, now, currentIntervalDeadline);
    }

    public ProviderTrack asProviderTrack() {
        return new ProviderTrack(MetadataSource.DISCOVERY, artist, title, stamp, "", "");
    }
}
