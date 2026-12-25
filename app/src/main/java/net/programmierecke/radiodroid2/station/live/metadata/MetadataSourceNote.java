package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The listener-facing note that belongs under the song in the player.
 *
 * <p>The internal source and timing model is much more detailed than anything
 * a listener needs to read while the radio plays. This class reduces it to a
 * small number of understandable notes. The Android fragment only chooses the
 * string for the note; it does not make the decision itself.</p>
 */
public final class MetadataSourceNote {

    public enum Kind {
        NONE,
        HINT,
        OUTDATED,
        CUSTOM,
        APPROXIMATE,
        XMPLAYLIST_CURRENT,
        XMPLAYLIST_STALE,
        STELLARTUNER_CURRENT,
        STELLARTUNER_STALE
    }

    private MetadataSourceNote() {
    }

    @NonNull
    public static Kind kind(boolean hasHint,
                            @Nullable String hintReason,
                            @Nullable MetadataSource source,
                            @Nullable TrackFreshness freshness) {
        if (hasHint) {
            return "third-party".equals(hintReason) ? Kind.HINT : Kind.OUTDATED;
        }
        if (source == MetadataSource.CUSTOM_URL) {
            return Kind.CUSTOM;
        }
        if (source == MetadataSource.DISCOVERY) {
            return freshness == TrackFreshness.VERIFIED ? Kind.NONE : Kind.APPROXIMATE;
        }
        if (source == MetadataSource.XMPLAYLIST) {
            return freshness == TrackFreshness.STALE
                    ? Kind.XMPLAYLIST_STALE : Kind.XMPLAYLIST_CURRENT;
        }
        if (source == MetadataSource.STELLARTUNER) {
            return freshness == TrackFreshness.STALE
                    ? Kind.STELLARTUNER_STALE : Kind.STELLARTUNER_CURRENT;
        }
        return Kind.NONE;
    }
}
