package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Chooses the track that is shown when more than one service knows it.
 *
 * <p>The user puts one service first. That service is asked first, and the
 * other one is only a way out: when the first service has nothing to say, the
 * other one is used. So a service that is down, or a service whose key is
 * wrong, does not leave the player without the name of the track.</p>
 *
 * <p>The class is plain Java, so the rule can be checked in a unit test.</p>
 */
public final class MetadataProviderChoice {

    private MetadataProviderChoice() {
    }

    /** Usable audio tags take precedence. A stale external value cannot win selection. */
    public static boolean preferEmbedded(@Nullable NormalizedTrackMetadata embedded) {
        return embedded != null && !embedded.getSongTitle().isEmpty()
                && embedded.getConfidence() != NormalizationConfidence.NONE;
    }

    @Nullable
    public static ProviderTrack freshTrack(@Nullable ProviderTrack track, long now) {
        return track != null && track.isUsable()
                && MetadataFreshness.classify(track.timestampMillis, now) == TrackFreshness.RECENT
                ? track : null;
    }

    /**
     * The track that shall be shown.
     *
     * <p>The track of the service that the user put first wins. When it has
     * nothing to say, the track of the other service is used.</p>
     *
     * @param preferred the service that the user put first.
     * @param preferredTrack the track of that service, may be null.
     * @param otherTrack the track of the other service, may be null.
     * @return the track to show, or null when no service knows one.
     */
    @Nullable
    public static ProviderTrack choose(@NonNull MetadataProvider preferred,
                                       @Nullable ProviderTrack preferredTrack,
                                       @Nullable ProviderTrack otherTrack) {
        if (preferredTrack != null && preferredTrack.isUsable()) {
            return preferredTrack;
        }
        if (otherTrack != null && otherTrack.isUsable()) {
            return otherTrack;
        }
        return null;
    }

    /**
     * The track of the service that the user put first, when it is there.
     *
     * <p>The order of the tracks follows the order of the services, so that
     * the caller does not have to know which service is which.</p>
     *
     * @param preferred the service that the user put first.
     * @param trackOfXmplaylist the track of the xmplaylist service, may be null.
     * @param trackOfStellarTuner the track of the StellarTunerLog service, may
     *                            be null.
     * @return the track of the service that the user put first, or null.
     */
    @Nullable
    public static ProviderTrack preferredTrack(@NonNull MetadataProvider preferred,
                                               @Nullable ProviderTrack trackOfXmplaylist,
                                               @Nullable ProviderTrack trackOfStellarTuner) {
        if (preferred == MetadataProvider.STELLARTUNER) {
            return trackOfStellarTuner;
        }
        return trackOfXmplaylist;
    }

    /**
     * The track of the service that the user did not put first.
     *
     * @param preferred the service that the user put first.
     * @param trackOfXmplaylist the track of the xmplaylist service, may be null.
     * @param trackOfStellarTuner the track of the StellarTunerLog service, may
     *                            be null.
     * @return the track of the other service, or null.
     */
    @Nullable
    public static ProviderTrack otherTrack(@NonNull MetadataProvider preferred,
                                            @Nullable ProviderTrack trackOfXmplaylist,
                                            @Nullable ProviderTrack trackOfStellarTuner) {
        if (preferred == MetadataProvider.STELLARTUNER) {
            return trackOfXmplaylist;
        }
        return trackOfStellarTuner;
    }
}
