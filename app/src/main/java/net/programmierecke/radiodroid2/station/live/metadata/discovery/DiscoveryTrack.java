package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.ProviderTrack;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

/** An exactly identified source record. Unknown audio delay is never promoted to VERIFIED. */
public final class DiscoveryTrack {
    public final String artist, title;
    public final long stamp;

    public DiscoveryTrack(String artist, String title, long stamp) {
        this.artist = artist.trim();
        this.title = title.trim();
        this.stamp = stamp;
    }

    public boolean fresh(long now) {
        return !title.isEmpty() && !title.equalsIgnoreCase("null") && !title.equalsIgnoreCase("undefined")
                && title.indexOf('\n') < 0 && title.indexOf('\r') < 0
                && artist.indexOf('\n') < 0 && artist.indexOf('\r') < 0
                && title.length() <= 1024 && artist.length() <= 1024
                && MetadataFreshness.classify(stamp, now) == TrackFreshness.RECENT;
    }

    public ProviderTrack asProviderTrack() {
        return new ProviderTrack(MetadataSource.DISCOVERY, artist, title, stamp, "", "");
    }
}
