package net.programmierecke.radiodroid2.radiobrowser;

/**
 * The copy of the directory of the radio browser that the app keeps.
 *
 * <p>The app keeps the list of the stations of the radio browser, so that it
 * has a directory to show when the network is not there. An empty answer
 * from the radio browser - a mirror that is down, a question that was not
 * answered - must not throw that copy away: the app would have no directory
 * left, and the screen of the stations would be empty until the next
 * answer.</p>
 *
 * <p>The rule is in a class of its own, so that it can be checked without
 * Android.</p>
 */
public final class DirectoryList {

    private DirectoryList() {
    }

    /**
     * Whether the answer of the radio browser may replace the saved list.
     *
     * @param sizeOfTheAnswer how many stations the answer holds.
     * @return true when the answer holds at least one station, false when it
     *         is empty and the saved list has to stay.
     */
    public static boolean replacesTheSavedList(int sizeOfTheAnswer) {
        return sizeOfTheAnswer > 0;
    }
}
