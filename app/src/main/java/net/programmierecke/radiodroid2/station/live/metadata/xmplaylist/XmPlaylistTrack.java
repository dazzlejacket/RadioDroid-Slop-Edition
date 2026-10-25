package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One track that a channel of the SiriusXM service plays.
 */
public class XmPlaylistTrack {

    /** The name of the track. */
    public final String title;

    /** The names of the artists, in the order they were written. */
    public final List<String> artists;

    /** The time the track was played, in milliseconds since the epoch. */
    public final long timestampMillis;

    /** The address of the picture of the album, or an empty string. */
    public final String albumImageUrl;

    public XmPlaylistTrack(@NonNull String title, @NonNull List<String> artists, long timestampMillis,
                           @Nullable String albumImageUrl) {
        this.title = title == null ? "" : title.trim();
        this.artists = (artists == null) ? new ArrayList<>() : new ArrayList<>(artists);
        this.timestampMillis = timestampMillis;
        this.albumImageUrl = albumImageUrl == null ? "" : albumImageUrl.trim();
    }

    /**
     * The artists as one text.
     *
     * <p>The names of several artists are joined with a comma, which is the
     * way the rest of the app shows them.</p>
     */
    @NonNull
    public String getArtistText() {
        StringBuilder builder = new StringBuilder();
        for (String artist : artists) {
            if (artist == null || artist.trim().isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(artist.trim());
        }
        return builder.toString();
    }

    /** Whether the track has everything that is needed to be shown. */
    public boolean isUsable() {
        return !title.isEmpty() && !getArtistText().isEmpty();
    }
}
