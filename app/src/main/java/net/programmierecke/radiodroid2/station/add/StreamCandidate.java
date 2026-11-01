package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A stream that the app found and that may be played.
 *
 * <p>Every candidate says where it came from, so that the user can tell
 * the candidates of a station apart and so that the log can name the way
 * the candidate was found.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class StreamCandidate {

    /** The way the candidate was found. */
    public enum Origin {
        /** The address that the user typed was already a stream. */
        TYPED,
        /** The address was found in the directory of the radio browser. */
        DIRECTORY,
        /** The address was found in the text of the page of the station. */
        PAGE,
        /** The address was found in a script of the page of the station. */
        SCRIPT,
        /** The address was found in a panel of the server of the station. */
        PANEL,
        /** The address was found in a player that another site holds. */
        EMBED
    }

    /** The address of the stream. */
    @NonNull
    public final String streamUrl;

    /** The way the candidate was found. */
    @NonNull
    public final Origin origin;

    /** The name of the station, may be empty. */
    @NonNull
    public final String name;

    /** The address of the page of the station, may be empty. */
    @NonNull
    public final String homePageUrl;

    /** The name of the kind of the answer of the server, may be empty. */
    @NonNull
    public final String contentType;

    /**
     * A stream that the app found.
     *
     * @param streamUrl    the address of the stream.
     * @param origin       the way the candidate was found.
     * @param name         the name of the station, may be null.
     * @param homePageUrl  the address of the page of the station, may be null.
     * @param contentType  the name of the kind of the answer, may be null.
     */
    public StreamCandidate(@NonNull String streamUrl, @NonNull Origin origin,
                           @Nullable String name, @Nullable String homePageUrl,
                           @Nullable String contentType) {
        this.streamUrl = streamUrl;
        this.origin = origin;
        this.name = name == null ? "" : name;
        this.homePageUrl = homePageUrl == null ? "" : homePageUrl;
        this.contentType = contentType == null ? "" : contentType;
    }

    /**
     * The name that is shown to the user.
     *
     * @return the name of the station, or the address of the stream when the
     *         station has no name.
     */
    @NonNull
    public String getDisplayName() {
        if (!name.trim().isEmpty()) {
            return name.trim();
        }
        return streamUrl;
    }

    /**
     * Whether two candidates are the same stream.
     *
     * <p>The address is compared without the case and without the spaces
     * around it, so that the same stream is not offered twice.</p>
     *
     * @param other the other candidate, may be null.
     * @return true when both candidates name the same stream.
     */
    public boolean isSameStream(@Nullable StreamCandidate other) {
        if (other == null) {
            return false;
        }
        return streamUrl.trim().equalsIgnoreCase(other.streamUrl.trim());
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof StreamCandidate)) {
            return false;
        }
        return streamUrl.equals(((StreamCandidate) other).streamUrl);
    }

    @Override
    public int hashCode() {
        return streamUrl.hashCode();
    }
}
