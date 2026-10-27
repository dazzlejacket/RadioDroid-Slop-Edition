package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

/**
 * Finds the channel of xmplaylist that belongs to a station of the app.
 *
 * <p>The channel is looked for in the order that is the most reliable
 * first:</p>
 *
 * <ol>
 *     <li>{@link #RULE_STABLE_ID} - the station carries the stable number of
 *     the channel. The number of the service does not change when the channel
 *     is renamed, so it is the best thing to match by.</li>
 *     <li>{@link #RULE_CHANNEL_NUMBER} - the station carries the number of
 *     the channel in the service, for example "2" for "SiriusXM Hits 1".</li>
 *     <li>{@link #RULE_NORMALIZED_NAME} - the name of the station is compared
 *     with the names of the channels. This is the last way out, because the
 *     playlists write the names in many ways and the service may rename a
 *     channel.</li>
 * </ol>
 *
 * <p>The rule that found the channel is part of the answer, so the app can
 * write it into its log and can store the stable number of the channel at the
 * station. The next time the station plays, it is found by that number.</p>
 *
 * <p>The class has no Android dependency, so the rules can be tested in a
 * unit test.</p>
 */
public final class XmPlaylistChannelResolver {

    /** The channel was found by the stable number of the channel. */
    public static final String RULE_STABLE_ID = "stable_id";

    /** The channel was found by the number of the channel. */
    public static final String RULE_CHANNEL_NUMBER = "channel_number";

    /** The channel was found by the name of the station. */
    public static final String RULE_NORMALIZED_NAME = "normalized_name";

    /** No channel of the service belongs to the station. */
    public static final String RULE_NONE = "none";

    private XmPlaylistChannelResolver() {
    }

    /**
     * The answer of the lookup.
     */
    public static final class Result {

        /** The channel that belongs to the station, or null. */
        @Nullable
        public final XmPlaylistChannel channel;

        /** The rule that found the channel, one of the RULE_... values. */
        @NonNull
        public final String rule;

        /**
         * Whether the channel was found without a guess.
         *
         * <p>The stable number and the number of the channel belong to the
         * channel, so a match by them cannot be wrong. A match by the name of
         * the station can be wrong, because the playlists write the names in
         * many ways. The app may keep the identity of the channel only when
         * the match was certain.</p>
         */
        public final boolean certain;

        public Result(@Nullable XmPlaylistChannel channel, @NonNull String rule) {
            this(channel, rule, false);
        }

        public Result(@Nullable XmPlaylistChannel channel, @NonNull String rule, boolean certain) {
            this.channel = channel;
            this.rule = (rule == null || rule.isEmpty()) ? RULE_NONE : rule;
            this.certain = certain && channel != null;
        }

        /** Whether a channel was found. */
        public boolean isResolved() {
            return channel != null;
        }

        /**
         * Whether the channel was found without a guess.
         *
         * @return true when the answer can be kept.
         */
        public boolean isCertain() {
            return certain;
        }
    }

    /**
     * Finds the channel that belongs to a station.
     *
     * @param channels the channels of the service.
     * @param stationChannelId the stable number of the channel that the
     *                         station carries, may be empty.
     * @param stationChannelNumber the number of the channel that the station
     *                             carries, may be empty.
     * @param stationName the name of the station, as it was written in the
     *                   playlist.
     * @return the channel and the rule that found it. The channel is null
     *         when no channel fits.
     */
    @NonNull
    public static Result resolve(@Nullable List<XmPlaylistChannel> channels,
                                 @Nullable String stationChannelId,
                                 @Nullable String stationChannelNumber,
                                 @Nullable String stationName) {
        if (channels == null || channels.isEmpty()) {
            return new Result(null, RULE_NONE);
        }

        String wantedId = (stationChannelId == null) ? "" : stationChannelId.trim();
        if (!wantedId.isEmpty()) {
            XmPlaylistChannel byId = findById(channels, wantedId);
            if (byId != null) {
                return new Result(byId, RULE_STABLE_ID, true);
            }
        }

        String wantedNumber = (stationChannelNumber == null) ? "" : stationChannelNumber.trim();
        if (!wantedNumber.isEmpty()) {
            XmPlaylistChannel byNumber = findByNumber(channels, wantedNumber);
            if (byNumber != null) {
                return new Result(byNumber, RULE_CHANNEL_NUMBER, true);
            }
        }

        // Some Xtream providers prepend a media-type label to every radio entry.
        // Strip only this explicit prefix, never words inside an actual channel name.
        String matchName = stationName == null ? null
                : stationName.replaceFirst("(?i)^\\s*radio\\s*:\\s*", "");
        XmPlaylistMatcher.Match match = XmPlaylistMatcher.findBestMatch(channels, matchName);
        if (match != null) {
            // A match by the name is only certain when the names are the same.
            // A match that is only near is a guess, and a guess must not be
            // kept, because it cannot be taken back.
            return new Result(channels.get(match.getIndex()), RULE_NORMALIZED_NAME,
                    match.isExact());
        }

        return new Result(null, RULE_NONE);
    }

    /**
     * Finds the channel by the stable number that the station carries.
     *
     * <p>The number of the station can also be the short name of the channel,
     * because that is the other thing that names a channel of the service.</p>
     */
    @Nullable
    private static XmPlaylistChannel findById(@NonNull List<XmPlaylistChannel> channels,
                                             @NonNull String wantedId) {
        for (XmPlaylistChannel channel : channels) {
            if (!channel.id.isEmpty() && channel.id.equalsIgnoreCase(wantedId)) {
                return channel;
            }
        }

        for (XmPlaylistChannel channel : channels) {
            if (!channel.deeplink.isEmpty() && channel.deeplink.equalsIgnoreCase(wantedId)) {
                return channel;
            }
        }

        String normalized = XmPlaylistChannel.normalize(wantedId);
        if (!normalized.isEmpty()) {
            for (XmPlaylistChannel channel : channels) {
                String channelDeeplink = channel.getNormalizedDeeplink();
                if (!channelDeeplink.isEmpty() && channelDeeplink.equals(normalized)) {
                    return channel;
                }
            }
        }

        return null;
    }

    /**
     * Finds the channel by the number that the station carries.
     *
     * <p>The numbers are compared as numbers, so "02" is the same as "2".</p>
     */
    @Nullable
    private static XmPlaylistChannel findByNumber(@NonNull List<XmPlaylistChannel> channels,
                                                 @NonNull String wantedNumber) {
        for (XmPlaylistChannel channel : channels) {
            if (!channel.number.isEmpty() && channel.number.equalsIgnoreCase(wantedNumber)) {
                return channel;
            }
        }

        Long wanted = asNumber(wantedNumber);
        if (wanted == null) {
            return null;
        }

        for (XmPlaylistChannel channel : channels) {
            Long number = asNumber(channel.number);
            if (number != null && number.longValue() == wanted.longValue()) {
                return channel;
            }
        }

        return null;
    }

    /**
     * Reads a number of the service.
     *
     * @return the number, or null when the text is not a number.
     */
    @Nullable
    private static Long asNumber(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
