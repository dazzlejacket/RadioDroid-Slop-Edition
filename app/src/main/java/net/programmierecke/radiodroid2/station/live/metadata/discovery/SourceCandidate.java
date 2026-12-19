package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import okhttp3.HttpUrl;

/**
 * One place where the name of the track may be found, with the proof that the
 * place belongs to the station.
 *
 * <p>The class is plain Java, so that the rules that pick a place can be
 * checked in a unit test.</p>
 */
public final class SourceCandidate {

    /** The address of the place. */
    @NonNull
    public final HttpUrl url;

    /** The kind of the place, for example "station-json" or "icecast". */
    @NonNull
    public final String kind;

    /** The kind of the place in the order of the strength. */
    @NonNull
    public final MetadataSourceTier tier;

    /** The proof that the place belongs to the station. */
    @NonNull
    public final MetadataIdentityProof proof;

    /** Why the proof holds, for the log. */
    @NonNull
    public final String evidence;

    /** Optional parser configuration of a bundled connector, may be null. */
    @Nullable
    public final org.json.JSONObject config;

    /**
     * A place where the name of the track may be found.
     *
     * @param url      the address of the place
     * @param kind     the kind of the place
     * @param tier     the kind of the place in the order of the strength
     * @param proof    the proof that the place belongs to the station
     * @param evidence why the proof holds
     */
    public SourceCandidate(@NonNull HttpUrl url, @NonNull String kind,
                           @NonNull MetadataSourceTier tier,
                           @NonNull MetadataIdentityProof proof, @NonNull String evidence) {
        this(url, kind, tier, proof, evidence, null);
    }

    public SourceCandidate(@NonNull HttpUrl url, @NonNull String kind,
                           @NonNull MetadataSourceTier tier,
                           @NonNull MetadataIdentityProof proof, @NonNull String evidence,
                           @Nullable org.json.JSONObject config) {
        this.url = url;
        this.kind = kind;
        this.tier = tier;
        this.proof = proof;
        this.evidence = evidence;
        this.config = config;
    }

    /**
     * The same place with a different proof.
     *
     * @param proof    the new proof
     * @param evidence why the new proof holds
     * @return a new candidate.
     */
    @NonNull
    public SourceCandidate withProof(@NonNull MetadataIdentityProof proof, @NonNull String evidence) {
        return new SourceCandidate(url, kind, tier, proof, evidence, config);
    }

    /**
     * The same place in another tier.
     *
     * @param tier the new tier
     * @return a new candidate.
     */
    @NonNull
    public SourceCandidate withTier(@NonNull MetadataSourceTier tier) {
        return new SourceCandidate(url, kind, tier, proof, evidence, config);
    }

    @NonNull
    public SourceCandidate withConfig(@Nullable org.json.JSONObject newConfig) {
        return new SourceCandidate(url, kind, tier, proof, evidence, newConfig);
    }

    /**
     * The key that names this place in the cache and in the log.
     *
     * @return a short key.
     */
    @NonNull
    public String getKey() {
        return tier.getShortName() + "|" + kind + "|" + url;
    }

    /**
     * Whether the place may be used.
     *
     * @return true when there is a proof that the place belongs to the station.
     */
    public boolean isUsable() {
        return proof.isUsable();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SourceCandidate)) {
            return false;
        }
        SourceCandidate that = (SourceCandidate) other;
        return url.equals(that.url) && kind.equals(that.kind) && tier == that.tier;
    }

    @Override
    public int hashCode() {
        return url.hashCode() * 31 + kind.hashCode() * 7 + tier.getOrder();
    }
}
