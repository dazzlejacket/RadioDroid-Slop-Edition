package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import androidx.annotation.NonNull;

/**
 * The track that plays on a channel, as the StellarTunerLog service names it.
 *
 * <p>The service answers with one entry per channel. The entry carries the
 * name of the artist, the name of the song, the album, and the kind of the
 * entry, which tells a song from a commercial.</p>
 */
public final class StellarTunerTrack {

    /** The key of the channel in the answers of the service. */
    @NonNull
    public final String channelId;

    /** The name of the channel. */
    @NonNull
    public final String channelName;

    /** The number of the channel. */
    @NonNull
    public final String channelNumber;

    /** The name of the artist, may be empty. */
    @NonNull
    public final String artist;

    /** The name of the song, may be empty. */
    @NonNull
    public final String title;

    /** The name of the album, may be empty. */
    @NonNull
    public final String album;

    /**
     * The kind of the entry, which tells a song from a commercial.
     *
     * <p>The service writes for example {@code Song}, {@code Spot} or
     * {@code Talk}. The value is kept as it comes, so that the app does not
     * have to know the names of all of them.</p>
     */
    @NonNull
    public final String cutType;

    /**
     * A track of the service.
     *
     * @param channelId the key of the channel.
     * @param channelName the name of the channel.
     * @param channelNumber the number of the channel.
     * @param artist the name of the artist.
     * @param title the name of the song.
     * @param album the name of the album.
     * @param cutType the kind of the entry.
     */
    public StellarTunerTrack(@NonNull String channelId, @NonNull String channelName,
                             @NonNull String channelNumber, @NonNull String artist,
                             @NonNull String title, @NonNull String album,
                             @NonNull String cutType) {
        this.channelId = channelId;
        this.channelName = channelName;
        this.channelNumber = channelNumber;
        this.artist = artist;
        this.title = title;
        this.album = album;
        this.cutType = cutType;
    }
}
