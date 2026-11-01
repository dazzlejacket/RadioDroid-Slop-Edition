package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What the search for a stream found.
 *
 * <p>The search has three outcomes. It found one stream, it found more than
 * one, or it found nothing. More than one is a question to the user and not
 * a guess: regional branches of one network publish the same address of the
 * page of their brand, and a guess could easily be a station of another
 * country.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class Resolution {

    /** How the search ended. */
    public enum Outcome {
        /** One stream was found. */
        FOUND,
        /** More than one stream was found, the user has to choose. */
        AMBIGUOUS,
        /** No stream was found. */
        NOT_FOUND
    }

    /** How the search ended. */
    @NonNull
    public final Outcome outcome;

    /** The streams that were found, never empty when the outcome is FOUND. */
    @NonNull
    public final List<StreamCandidate> candidates;

    /** Why the search ended the way it ended, for the log. */
    @NonNull
    public final String note;

    /**
     * The address of the station was refused by the server of the station.
     *
     * <p>That is the sign of a block that is aimed at traffic that looks
     * like the traffic of a tunnel, and it is a far more useful message for
     * the user than "the address could not be reached".</p>
     */
    public final boolean tlsBlocked;

    /**
     * The result of a search.
     *
     * @param outcome    how the search ended.
     * @param candidates the streams that were found.
     * @param note       why the search ended the way it ended.
     * @param tlsBlocked whether the address was refused by the server.
     */
    public Resolution(@NonNull Outcome outcome, @Nullable List<StreamCandidate> candidates,
                      @NonNull String note, boolean tlsBlocked) {
        this.outcome = outcome;
        this.candidates = candidates == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(candidates));
        this.note = note;
        this.tlsBlocked = tlsBlocked;
    }

    /**
     * The result of a search that found one stream.
     *
     * @param candidate the stream that was found.
     * @return the result.
     */
    @NonNull
    public static Resolution found(@NonNull StreamCandidate candidate) {
        List<StreamCandidate> one = new ArrayList<>();
        one.add(candidate);
        return new Resolution(Outcome.FOUND, one, "found", false);
    }

    /**
     * The result of a search that found more than one stream.
     *
     * @param candidates the streams that were found.
     * @return the result.
     */
    @NonNull
    public static Resolution ambiguous(@NonNull List<StreamCandidate> candidates) {
        return new Resolution(Outcome.AMBIGUOUS, candidates, "ambiguous", false);
    }

    /**
     * The result of a search that found nothing.
     *
     * @param note       why the search ended.
     * @param tlsBlocked whether the address was refused by the server.
     * @return the result.
     */
    @NonNull
    public static Resolution notFound(@NonNull String note, boolean tlsBlocked) {
        return new Resolution(Outcome.NOT_FOUND, null, note, tlsBlocked);
    }

    /**
     * Whether the search found a stream that may be played.
     *
     * @return true when one stream was found.
     */
    public boolean isUsable() {
        return outcome == Outcome.FOUND && !candidates.isEmpty();
    }
}
