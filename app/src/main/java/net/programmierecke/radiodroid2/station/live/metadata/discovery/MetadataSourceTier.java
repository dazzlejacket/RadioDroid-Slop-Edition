package net.programmierecke.radiodroid2.station.live.metadata.discovery;

/**
 * The kinds of places where the name of the track can come from.
 *
 * <p>The order of the values is the order of the strength of the source. A
 * name that the stream itself carries is the name of the audio that plays
 * right now. A name that the platform of the stream carries is the name of
 * the audio, as long as the platform names the exact mount that the app
 * listens to. A name that the station itself publishes on its own site is the
 * name of the station, but the app has to prove that the site belongs to the
 * stream before it may show it. A name that a third party publishes is the
 * name of the third party, and it is only a hint.</p>
 *
 * <p>The order of the values is written into the saved state of the player by
 * their place in this list, so a new value belongs at the end of the list.</p>
 */
public enum MetadataSourceTier {

    /** The tags of the stream itself. */
    EMBEDDED(0),

    /** The status of the platform that carries the stream. */
    PLATFORM(1),

    /** An interface of the station itself, for example a list of songs. */
    STATION_API(2),

    /** A page of the station itself that lists the songs. */
    STATION_PAGE(3),

    /** A service outside of the station that keeps a list of the songs. */
    THIRD_PARTY(4),

    /** An address that the user gave with their own hands. */
    MANUAL(5);

    private final int order;

    MetadataSourceTier(int order) {
        this.order = order;
    }

    /**
     * The place of the tier in the order of the strength.
     *
     * @return the smaller the number, the stronger the source.
     */
    public int getOrder() {
        return order;
    }

    /**
     * Whether a source of this tier may name the track that plays right now.
     *
     * <p>Only a source that belongs to the station itself, or to the platform
     * that carries the stream, may say that a track plays now. A third party
     * may only hint at the name of a track.</p>
     *
     * @return true when the tier may be shown as the song that plays now.
     */
    public boolean mayClaimNowPlaying() {
        return this == EMBEDDED || this == PLATFORM || this == STATION_API
                || this == STATION_PAGE || this == MANUAL;
    }

    /**
     * The name of the tier for the log.
     *
     * @return a short name in English.
     */
    public String getShortName() {
        switch (this) {
            case EMBEDDED:
                return "embedded";
            case PLATFORM:
                return "platform";
            case STATION_API:
                return "station-api";
            case STATION_PAGE:
                return "station-page";
            case THIRD_PARTY:
                return "third-party";
            default:
                return "manual";
        }
    }
}
