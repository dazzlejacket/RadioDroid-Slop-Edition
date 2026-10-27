package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import androidx.annotation.NonNull;

/**
 * A channel of the StellarTunerLog service.
 *
 * <p>The service writes two numbers for every channel: its own key, which is
 * the name under which the channel is found in the answer about the tracks,
 * and the stable number of the channel, which does not change when the
 * service renames the channel.</p>
 *
 * <p>The stable number is the same value that the xmplaylist service uses,
 * so the identity of a channel that the app already keeps at a station works
 * with this service too.</p>
 */
public final class StellarTunerChannel {

    /** The key of the channel in the answers of the service. */
    @NonNull
    public final String id;

    /** The stable number of the channel, the same value as at xmplaylist. */
    @NonNull
    public final String guid;

    /** The name of the channel. */
    @NonNull
    public final String name;

    /** The number of the channel. */
    @NonNull
    public final String number;

    /**
     * A channel of the service.
     *
     * @param id the key of the channel in the answers.
     * @param guid the stable number of the channel.
     * @param name the name of the channel.
     * @param number the number of the channel.
     */
    public StellarTunerChannel(@NonNull String id, @NonNull String guid,
                                @NonNull String name, @NonNull String number) {
        this.id = id;
        this.guid = guid;
        this.name = name;
        this.number = number;
    }
}
