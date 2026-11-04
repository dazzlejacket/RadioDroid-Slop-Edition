package net.programmierecke.radiodroid2.players;

/**
 * Tells which lookup of the link of a station is the current one.
 *
 * <p>The link of a station is looked up before the stream is opened, so a
 * station that the user picks needs a moment until it plays. When the user
 * picks another station in the meantime, the lookup of the first station is
 * still running. When it is finished, it would open its station and switch
 * the player away from the station the user picked last.</p>
 *
 * <p>Every lookup gets a number when it starts. A lookup may only open its
 * station when its number is still the current one. A lookup that was
 * overtaken is quietly dropped.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rules can
 * be checked in a unit test.</p>
 */
public final class PlayRequestGate {

    /** The number of the lookup that is the current one. */
    private long generation;

    /**
     * The number of a new lookup.
     *
     * <p>The lookup with this number is the current one from now on, until
     * another lookup is started.</p>
     *
     * @return the number of the new lookup.
     */
    public long next() {
        generation++;
        return generation;
    }

    /**
     * Is the lookup with this number the current one?
     *
     * @param token the number of the lookup.
     * @return true when the lookup may still open its station.
     */
    public boolean isCurrent(long token) {
        return token == generation;
    }

    /**
     * The number of the lookup that is the current one.
     *
     * @return the number.
     */
    public long current() {
        return generation;
    }
}
