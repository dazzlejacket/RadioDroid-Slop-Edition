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

    private XmPlaylistMatcher() {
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
        if (channels == null || channels.isEmpty() || stationName == null) {
            return NO_MATCH;
        }

        String needle = XmPlaylistChannel.normalize(stationName);
        if (needle.isEmpty()) {
            return NO_MATCH;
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

        return bestIndex;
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
