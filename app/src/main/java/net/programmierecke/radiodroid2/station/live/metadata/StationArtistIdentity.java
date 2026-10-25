package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The artist that belongs to a station.
 *
 * <p>A station of SiriusXM that belongs to an artist plays the songs of that
 * artist. The stations do not send the name of the artist, they send the
 * concert of the artist in the field of the artist. The mapping tells the app
 * which artist belongs to which station.</p>
 *
 * <p>The identity of the station is the identifier of the channel at the
 * xmplaylist service, because that one does not change when the station is
 * renamed. The number of the channel and the name of the station are the
 * fallbacks for the stations that are not mapped to a channel.</p>
 */
public final class StationArtistIdentity {

    private final String channelId;
    private final String channelNumber;
    private final String channelName;
    private final String artist;
    private final List<String> aliases;

    StationArtistIdentity(@NonNull String channelId,
                          @NonNull String channelNumber,
                          @NonNull String channelName,
                          @NonNull String artist,
                          @NonNull List<String> aliases) {
        this.channelId = channelId;
        this.channelNumber = channelNumber;
        this.channelName = channelName;
        this.artist = artist;
        this.aliases = Collections.unmodifiableList(new ArrayList<>(aliases));
    }

    /**
     * The identifier of the channel at the xmplaylist service. Empty when the
     * station is not a channel of that service.
     */
    @NonNull
    public String getChannelId() {
        return channelId;
    }

    /**
     * The number of the channel, for example {@code 22} for Pearl Jam Radio.
     * Empty when the station is not a channel of SiriusXM.
     */
    @NonNull
    public String getChannelNumber() {
        return channelNumber;
    }

    /**
     * The name of the channel at the xmplaylist service.
     */
    @NonNull
    public String getChannelName() {
        return channelName;
    }

    /**
     * The artist that plays on the station.
     */
    @NonNull
    public String getArtist() {
        return artist;
    }

    /**
     * The other names that the station is known by.
     */
    @NonNull
    public List<String> getAliases() {
        return aliases;
    }

    /**
     * Whether the name is the name of this station.
     */
    boolean matchesName(@Nullable String stationName) {
        if (stationName == null) {
            return false;
        }
        String needle = normalizeName(stationName);
        if (needle.isEmpty()) {
            return false;
        }
        if (needle.equals(normalizeName(channelName))) {
            return true;
        }
        for (String alias : aliases) {
            if (needle.equals(normalizeName(alias))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reduces a name to the letters and the digits in it, so that
     * {@code Pearl Jam Radio} and {@code pearljamradio} are the same name.
     */
    static String normalizeName(@Nullable String name) {
        if (name == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(name.length());
        String lower = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    @Override
    public String toString() {
        return channelName + " -> " + artist;
    }

    /**
     * The stations of SiriusXM that play the music of one artist.
     *
     * <p>The identifiers of the channels are the ones of the xmplaylist
     * service, they were read from the list of the channels on the 25th of
     * October 2026. A station that is not in this list is not changed.</p>
     */
    public static final class Registry {

        private static final List<StationArtistIdentity> IDENTITIES =
                Collections.unmodifiableList(Arrays.asList(
                        new StationArtistIdentity(
                                "727fa612-6e53-458e-720d-b662dc974e5d", "20",
                                "E Street Radio", "Bruce Springsteen",
                                Arrays.asList("E Street", "E-Street Radio")),
                        new StationArtistIdentity(
                                "cdc9bee8-9317-37fa-ec8e-464096670c60", "22",
                                "Pearl Jam Radio", "Pearl Jam",
                                Arrays.asList("Pearl Jam Radio HD")),
                        new StationArtistIdentity(
                                "067801cb-bb3f-1707-dd21-d77e06bb27c0", "23",
                                "Grateful Dead", "Grateful Dead",
                                Arrays.asList("Grateful Dead Channel")),
                        new StationArtistIdentity(
                                "0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541", "29",
                                "Phish Radio", "Phish",
                                Arrays.asList("Phish Radio XM")),
                        new StationArtistIdentity(
                                "a4b7a4f7-af96-3ae6-53df-f78ff9ac9aab", "32",
                                "U2 X-Radio", "U2",
                                Arrays.asList("U2 X Radio", "U2 X-Radio SiriusXM"))));

        private Registry() {
        }

        /**
         * All the stations that are known to belong to an artist.
         */
        @NonNull
        public static List<StationArtistIdentity> all() {
            return IDENTITIES;
        }

        /**
         * The artist that belongs to a station.
         *
         * <p>The identifier of the channel is the strongest sign, then the
         * number of the channel, and the name of the station is the last
         * fallback.</p>
         *
         * @param channelId     the identifier of the channel at the xmplaylist
         *                      service, may be empty
         * @param channelNumber the number of the channel, may be empty
         * @param stationName   the name of the station, may be empty
         * @return the identity of the station, or {@code null} when the station
         *         does not belong to an artist
         */
        @Nullable
        public static StationArtistIdentity find(@Nullable String channelId,
                                                 @Nullable String channelNumber,
                                                 @Nullable String stationName) {
            String wantedId = trimToEmpty(channelId);
            if (!wantedId.isEmpty()) {
                for (StationArtistIdentity identity : IDENTITIES) {
                    if (identity.getChannelId().equalsIgnoreCase(wantedId)) {
                        return identity;
                    }
                }
            }

            String wantedNumber = trimToEmpty(channelNumber);
            if (!wantedNumber.isEmpty()) {
                for (StationArtistIdentity identity : IDENTITIES) {
                    if (identity.getChannelNumber().equals(wantedNumber)) {
                        return identity;
                    }
                }
            }

            for (StationArtistIdentity identity : IDENTITIES) {
                if (identity.matchesName(stationName)) {
                    return identity;
                }
            }

            return null;
        }

        private static String trimToEmpty(@Nullable String value) {
            return value == null ? "" : value.trim();
        }
    }
}
