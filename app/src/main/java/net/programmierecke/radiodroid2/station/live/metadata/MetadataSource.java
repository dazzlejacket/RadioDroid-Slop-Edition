package net.programmierecke.radiodroid2.station.live.metadata;

/**
 * Where the information about the track that is playing came from.
 *
 * <p>The order of the values is the order of the preference of the app: a
 * fresh value of an external service for a channel that is mapped to it is
 * better than what the stream reports, and what the stream reports is better
 * than the name of the station.</p>
 */
public enum MetadataSource {

    /**
     * Nothing is known about the track. The name of the station is shown.
     */
    NONE,

    /**
     * The track was read from the title of the stream (ICY).
     */
    STREAM,

    /**
     * The track was read from the tags of the stream (ID3). The stream sent
     * the artist in its own field.
     */
    STREAM_ID3,

    /**
     * The track was looked up at the xmplaylist service, because the stream of
     * the channel does not report it.
     */
    XMPLAYLIST,

    /**
     * No track is known. The name of the station is shown instead, so that the
     * user sees something that belongs to the station that is playing.
     */
    STATION_FALLBACK
}
