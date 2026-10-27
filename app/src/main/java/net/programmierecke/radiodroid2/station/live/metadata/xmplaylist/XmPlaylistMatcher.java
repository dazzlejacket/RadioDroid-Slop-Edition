package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Finds the channel of xmplaylist that belongs to a station of the app.
 *
 * <p>The playlists that bring SiriusXM into the app write the channels in
 * many ways: "SiriusXM Hits 1", "SXM Hits 1", "Hits 1" or "HITSB1". The
 * matcher brings the names into one shape and looks for the channel that
 * fits the best.</p>
 *
 * <p>The class has no Android dependency, so the rules can be tested in a
 * unit test.</p>
 */
public final class XmPlaylistMatcher {

    /** The best match was not found. */
    public static final int NO_MATCH = -1;

    /**
     * The score of a match where the name of the station and the name of the
     * channel are the same.
     *
     * <p>A match with this score is not a guess: there is only one way to
     * write the name, so the channel is the one that the station means.</p>
     */
    public static final int EXACT_SCORE = 100;

    private XmPlaylistMatcher() {
    }

    /**
     * The channel that belongs to a station, with the score of the match.
     *
     * <p>The score says how sure the match is. A match that is not exact can
     * be wrong, and the app must not build something on it that it cannot
     * take back.</p>
     */
    public static final class Match {

        private final int index;
        private final int score;

        Match(int index, int score) {
            this.index = index;
            this.score = score;
        }

        /** The place of the channel in the list of the channels. */
        public int getIndex() {
            return index;
        }

        /** How well the channel fits the station. */
        public int getScore() {
            return score;
        }

        /**
         * Whether the name of the station and the name of the channel are the
         * same.
         *
         * @return true when the match is not a guess.
         */
        public boolean isExact() {
            return score >= EXACT_SCORE;
        }
    }

    /**
     * Finds the channel that belongs to a station.
     *
     * @param channels the channels of the service.
     * @param stationName the name of the station, as it was written in the
     *                   playlist.
     * @return the index of the channel in the list, or {@link #NO_MATCH} when
     *         no channel fits.
     */
    public static int findChannelIndex(@Nullable List<XmPlaylistChannel> channels,
                                       @Nullable String stationName) {
        Match match = findBestMatch(channels, stationName);
        return (match == null) ? NO_MATCH : match.index;
    }

    /**
     * Finds the channel that belongs to a station, with the score of the
     * match.
     *
     * @param channels the channels of the service.
     * @param stationName the name of the station, as it was written in the
     *                   playlist.
     * @return the match, or null when no channel fits.
     */
    @Nullable
    public static Match findBestMatch(@Nullable List<XmPlaylistChannel> channels,
                                      @Nullable String stationName) {
        if (channels == null || channels.isEmpty() || stationName == null) {
            return null;
        }

        String needle = XmPlaylistChannel.normalize(stationName);
        if (needle.isEmpty()) {
            return null;
        }

        int bestIndex = NO_MATCH;
        int bestScore = 0;

        for (int i = 0; i < channels.size(); i++) {
            XmPlaylistChannel channel = channels.get(i);
            int score = score(needle, channel);
            if (score > bestScore) {
                bestScore = score;
                bestIndex = i;
            }
        }

        if (bestIndex == NO_MATCH) {
            return null;
        }
        return new Match(bestIndex, bestScore);
    }

    /**
     * How well a channel fits a station.
     *
     * @param needle  the name of the station, brought into the normal shape.
     * @param channel the channel of the service.
     * @return the score. A score of 0 means that the channel does not fit.
     */
    static int score(@NonNull String needle, @NonNull XmPlaylistChannel channel) {
        String channelName = channel.getNormalizedName();
        String channelDeeplink = channel.getNormalizedDeeplink();

        if (needle.equals(channelName) || needle.equals(channelDeeplink)) {
            // The names are the same, so this is the channel.
            return 100;
        }

        if (channelName.isEmpty()) {
            return 0;
        }

        if (needle.startsWith(channelName)) {
            // The name of the station has something extra, for example the
            // "HD" that many playlists write behind the name.
            return 80;
        }

        if (channelName.startsWith(needle)) {
            // The channel has something extra that the station does not
            // have, for example the brand of the service.
            return 60;
        }

        if (!channelDeeplink.isEmpty() && needle.startsWith(channelDeeplink)) {
            return 70;
        }

        return 0;
    }

    /**
     * Whether the name of a station looks like a channel of the SiriusXM
     * service.
     *
     * <p>The stations of the service carry the brand in their name or their
     * number, so a station without them is not one.</p>
     */
    public static boolean looksLikeXmChannel(@Nullable String stationName) {
        if (stationName == null) {
            return false;
        }

        String lower = stationName.toLowerCase(Locale.US).trim();
        if (lower.isEmpty()) {
            return false;
        }

        return lower.contains("sirius") || lower.contains("sxm") || lower.startsWith("hits ")
                || lower.startsWith("hits1") || lower.startsWith("hits2");
    }
}
