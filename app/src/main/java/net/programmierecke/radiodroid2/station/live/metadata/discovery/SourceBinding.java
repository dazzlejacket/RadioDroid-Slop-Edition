package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

import okhttp3.HttpUrl;

/**
 * A place that was proven to belong to a station.
 *
 * <p>The search for the place of the songs of a station walks the site of the
 * station and asks the platform of the stream. That work is worth keeping,
 * because the place of the songs of a station does not change from one day
 * to the next. The binding is only kept when it was proven, and it is
 * dropped when it was not used for a long time.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class SourceBinding {

    /** How long a binding is kept before it is looked for again. */
    public static final long MAX_AGE_MILLIS = 30L * 24 * 60 * 60 * 1000L;

    /** The address of the stream of the station. */
    @NonNull
    public final String streamUrl;

    /** The address of the place that names the songs. */
    @NonNull
    public final String endpointUrl;

    /** The kind of the place. */
    @NonNull
    public final String kind;

    /** The kind of the place in the order of the strength. */
    @NonNull
    public final MetadataSourceTier tier;

    /** The proof that the place belongs to the station. */
    @NonNull
    public final MetadataIdentityProof proof;

    /** The moment at which the place was proven. */
    public final long verifiedAt;

    /**
     * A place that was proven to belong to a station.
     *
     * @param streamUrl   the address of the stream of the station
     * @param endpointUrl the address of the place that names the songs
     * @param kind        the kind of the place
     * @param tier        the kind of the place in the order of the strength
     * @param proof       the proof that the place belongs to the station
     * @param verifiedAt  the moment at which the place was proven
     */
    public SourceBinding(@NonNull String streamUrl, @NonNull String endpointUrl, @NonNull String kind,
                         @NonNull MetadataSourceTier tier, @NonNull MetadataIdentityProof proof,
                         long verifiedAt) {
        this.streamUrl = streamUrl;
        this.endpointUrl = endpointUrl;
        this.kind = kind;
        this.tier = tier;
        this.proof = proof;
        this.verifiedAt = verifiedAt;
    }

    /**
     * The binding as a place that the search can use.
     *
     * @return the place, or null when the address is not an address.
     */
    @Nullable
    public SourceCandidate toCandidate() {
        HttpUrl url = HttpUrl.parse(endpointUrl);
        if (url == null) {
            return null;
        }
        return new SourceCandidate(url, kind, tier, proof, "the place was proven before");
    }

    /**
     * Whether the binding may still be used.
     *
     * @param now the moment of the search
     * @return true when the binding is young enough.
     */
    public boolean isFresh(long now) {
        return verifiedAt > 0 && now >= verifiedAt && now - verifiedAt <= MAX_AGE_MILLIS;
    }

    /**
     * The key under which the binding is kept.
     *
     * @return a short key.
     */
    @NonNull
    public String getKey() {
        return streamUrl.toLowerCase(Locale.ROOT);
    }
}
