package net.programmierecke.radiodroid2.station.live.metadata.discovery;

/**
 * The proof that a source of metadata really belongs to the station that the
 * app listens to.
 *
 * <p>The name of a track is easy to find and easy to mix up. A stream that
 * carries no name is often served by a host that carries the names of many
 * other streams, and a page of a third party may follow a different channel
 * of the same station. So a source is only used when there is a proof that it
 * belongs to this stream, and the proof is kept next to the name, so that a
 * reader of the log can see why the name was shown.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public enum MetadataIdentityProof {

    /** Nothing proves that the source belongs to the station. */
    NONE(0),

    /**
     * A service outside of the station names the station by a name that it
     * made up, and that name resembles the name of the station. The name of a
     * track of such a service is a hint and nothing more.
     */
    THIRD_PARTY_NAME(1),

    /**
     * A service outside of the station names the track, and a second,
     * independent source names the same track at the same time.
     */
    THIRD_PARTY_CORROBORATED(2),

    /**
     * The document is served by the site of the station, and it names the
     * station. The address of the site comes from the directory entry of the
     * station, which ties the stream to the site.
     */
    STATION_SELF(3),

    /** The user gave the address of the source with their own hands. */
    MANUAL(3),

    /**
     * The platform of the stream names the exact mount that the app listens
     * to, with the address of that mount.
     */
    PLATFORM_MOUNT(4),

    /**
     * The address of the stream of the station stands in the document of the
     * source. The station itself points at the stream that the app listens to.
     */
    STREAM_ECHO(5);

    private final int strength;

    MetadataIdentityProof(int strength) {
        this.strength = strength;
    }

    /**
     * How strong the proof is.
     *
     * @return the bigger the number, the stronger the proof.
     */
    public int getStrength() {
        return strength;
    }

    /**
     * Whether the proof is good enough to use the source at all.
     *
     * @return true when the source may be used.
     */
    public boolean isUsable() {
        return this != NONE;
    }

    /**
     * Whether the proof shows that the source belongs to the station itself.
     *
     * @return true when the station itself published the source.
     */
    public boolean isStationOwned() {
        return this == STREAM_ECHO || this == STATION_SELF || this == MANUAL;
    }

    /**
     * Whether the source may say that a track plays right now.
     *
     * <p>A service outside of the station may follow another channel of the
     * same station, so it may only hint at the name of a track. It may never
     * say that the track plays now, and it may never be the reason for a
     * scrobble.</p>
     *
     * @return true when the source may name the track that plays now.
     */
    public boolean mayClaimNowPlaying() {
        return isUsable() && this != THIRD_PARTY_NAME && this != THIRD_PARTY_CORROBORATED;
    }

    /**
     * Whether the source is only a hint.
     *
     * @return true when the source is outside of the station.
     */
    public boolean isHintOnly() {
        return this == THIRD_PARTY_NAME || this == THIRD_PARTY_CORROBORATED;
    }

    /**
     * The name of the proof for the log.
     *
     * @return a short name in English.
     */
    public String getShortName() {
        switch (this) {
            case STREAM_ECHO:
                return "stream-echo";
            case PLATFORM_MOUNT:
                return "platform-mount";
            case STATION_SELF:
                return "station-self";
            case THIRD_PARTY_CORROBORATED:
                return "third-party-corroborated";
            case THIRD_PARTY_NAME:
                return "third-party-name";
            case MANUAL:
                return "manual";
            default:
                return "none";
        }
    }
}
