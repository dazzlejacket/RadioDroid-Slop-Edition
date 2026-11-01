package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;

/**
 * The step that the search for a stream is at.
 *
 * <p>The user watches the button of the screen and sees the step. A user who
 * sees that the app is "reading the page of the station" understands that the
 * app is working and how much longer it may take. A spinner that turns
 * without a word says nothing at all.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public enum ResolverStage {

    /** The address that the user typed is looked at. */
    CHECKING_URL("checking_url"),

    /** The directory of the radio browser is looked at. */
    FINDING_STATION("finding_station"),

    /** The page of the station and its players are read. */
    TESTING_STREAMS("testing_streams"),

    /** The stream was found and the station may be added. */
    READY("ready"),

    /** The search found nothing that can be played. */
    FAILED("failed");

    private final String key;

    ResolverStage(String key) {
        this.key = key;
    }

    /**
     * The name of the step that the texts of the app use.
     *
     * @return the name of the step.
     */
    @NonNull
    public String getKey() {
        return key;
    }
}
