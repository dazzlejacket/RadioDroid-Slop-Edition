package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * The identity of the song a piece of artwork belongs to.
 *
 * <p>Album artwork is a property of the song, not of the place that named the
 * song. A provenance change (stream tags to a station playlist, a recent
 * playlist entry to a timing-verified one), a better album name, or a repeated
 * broadcast timestamp therefore does not justify throwing a correct cover
 * away. Only another artist or another title does.</p>
 *
 * <p>The class is plain Java without Android dependencies so the rule can be
 * tested directly.</p>
 */
public final class TrackArtworkIdentity {

    private TrackArtworkIdentity() {
    }

    /** Whether two metadata records describe the same song for artwork purposes. */
    public static boolean sameSong(@Nullable NormalizedTrackMetadata first,
                                   @Nullable NormalizedTrackMetadata second) {
        if (first == null || second == null) {
            return false;
        }
        return sameSong(first.getSongTitle(), first.getSongArtist(),
                second.getSongTitle(), second.getSongArtist());
    }

    /** Whether two artist/title pairs describe the same song for artwork purposes. */
    public static boolean sameSong(@Nullable String firstTitle, @Nullable String firstArtist,
                                   @Nullable String secondTitle, @Nullable String secondArtist) {
        String firstKey = key(firstTitle, firstArtist);
        return !firstKey.isEmpty() && firstKey.equals(key(secondTitle, secondArtist));
    }

    /**
     * The normalized identity key, empty when there is not enough song
     * information to look up or retain artwork.
     */
    public static String key(@Nullable String title, @Nullable String artist) {
        String cleanTitle = clean(title);
        String cleanArtist = clean(artist);
        if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) {
            return "";
        }
        return cleanTitle + "\n" + cleanArtist;
    }

    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }
}
