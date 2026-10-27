package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;

/**
 * What a service told the app about the track that plays right now.
 *
 * <p>Every service that can name a track answers in the same way: with the
 * name of the artist, the name of the song, the time the service saw it, and
 * the stable number of the channel it belongs to. The class holds that answer,
 * so that the rule that chooses between two services does not have to know
 * what a service is.</p>
 *
 * <p>The class is plain Java, so the rule can be checked in a unit test.</p>
 */
public final class ProviderTrack {

    /** Where the track came from. */
    @NonNull
    public final MetadataSource source;

    /** The name of the artist, may be empty. */
    @NonNull
    public final String artist;

    /** The name of the song, may be empty. */
    @NonNull
    public final String title;

    /** The time the service saw the track, in milliseconds. */
    public final long timestampMillis;

    /** The stable number of the channel, may be empty. */
    @NonNull
    public final String channelId;

    /** The number of the channel, may be empty. */
    @NonNull
    public final String channelNumber;

    /**
     * The track that a service reported.
     *
     * @param source where the track came from.
     * @param artist the name of the artist, may be null.
     * @param title the name of the song, may be null.
     * @param timestampMillis the time the service saw the track.
     * @param channelId the stable number of the channel, may be null.
     * @param channelNumber the number of the channel, may be null.
     */
    public ProviderTrack(@NonNull MetadataSource source, String artist, String title,
                         long timestampMillis, String channelId, String channelNumber) {
        this.source = source;
        this.artist = (artist == null) ? "" : artist.trim();
        this.title = (title == null) ? "" : title.trim();
        this.timestampMillis = timestampMillis;
        this.channelId = (channelId == null) ? "" : channelId.trim();
        this.channelNumber = (channelNumber == null) ? "" : channelNumber.trim();
    }

    /**
     * Whether the track can be shown.
     *
     * <p>A track without a name and without an artist says nothing, so it is
     * not shown.</p>
     *
     * @return true when the track carries something to show.
     */
    public boolean isUsable() {
        return !title.isEmpty() || !artist.isEmpty();
    }
}
