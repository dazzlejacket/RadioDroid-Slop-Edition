package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The identity of the channel of a station.
 *
 * <p>The identity is the pair of the stable number of the channel and the
 * number of the channel. The stable number of the service does not change when
 * the service renames the channel, so it is the sign that the app keeps at the
 * station: the next time the station plays, the channel is found by that sign
 * and not by the name of the station.</p>
 *
 * <p>The number of the channel belongs to the channel and not to the stream of
 * the station, so the number that the channel itself reports is the right one.</p>
 *
 * <p>The class has no Android dependency, so the rules can be tested in a unit
 * test.</p>
 */
public final class ChannelIdentity {

    private final String channelId;
    private final String channelNumber;

    /**
     * The identity of a channel.
     *
     * @param channelId the stable number of the channel, may be empty.
     * @param channelNumber the number of the channel, may be empty.
     */
    public ChannelIdentity(@Nullable String channelId, @Nullable String channelNumber) {
        this.channelId = trim(channelId);
        this.channelNumber = trim(channelNumber);
    }

    /**
     * The identity of a channel that is not known.
     */
    @NonNull
    public static ChannelIdentity empty() {
        return new ChannelIdentity("", "");
    }

    /**
     * The identity that the station should carry.
     *
     * <p>The stable number that the station carries is kept: the service does
     * not change it, and a station that was matched by the number of its
     * channel must not get the stable number of another channel that carries
     * the same number.</p>
     *
     * <p>The number of the channel is taken from the channel itself, because
     * the number belongs to the channel. A station that carried a wrong number
     * learns the right one.</p>
     *
     * @param known the identity that the station carries right now.
     * @param found the identity of the channel that was found.
     * @return the identity to write into the database.
     */
    @NonNull
    public static ChannelIdentity decide(@NonNull ChannelIdentity known, @NonNull ChannelIdentity found) {
        String id = known.channelId.isEmpty() ? found.channelId : known.channelId;
        String number = found.channelNumber.isEmpty() ? known.channelNumber : found.channelNumber;
        return new ChannelIdentity(id, number);
    }

    /**
     * Whether this identity says more than the other one.
     *
     * @param other the identity that the station carries right now.
     * @return true when the station would learn something new.
     */
    public boolean differsFrom(@NonNull ChannelIdentity other) {
        return !channelId.equals(other.channelId) || !channelNumber.equals(other.channelNumber);
    }

    /** The stable number of the channel. */
    @NonNull
    public String getChannelId() {
        return channelId;
    }

    /** The number of the channel. */
    @NonNull
    public String getChannelNumber() {
        return channelNumber;
    }

    /** Whether nothing is known about the channel. */
    public boolean isEmpty() {
        return channelId.isEmpty() && channelNumber.isEmpty();
    }

    @NonNull
    private static String trim(@Nullable String value) {
        return (value == null) ? "" : value.trim();
    }
}
