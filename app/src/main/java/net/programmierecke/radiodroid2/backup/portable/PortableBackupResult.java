package net.programmierecke.radiodroid2.backup.portable;

/**
 * The counts of a backup export or import.
 *
 * <p>For an export the counts say how many entries were written. For an
 * import the {@code added} counts say how many entries were new on the device
 * and the {@code skipped} counts say how many entries were already there or
 * were duplicates inside the backup.</p>
 */
public final class PortableBackupResult {

    public int settingsCount;
    public int favouritesAdded;
    public int favouritesSkipped;
    public int listeningHistoryAdded;
    public int listeningHistorySkipped;
    public int stationsAdded;
    public int stationsSkipped;
    public int foldersAdded;
    public int foldersSkipped;
    public int songHistoryAdded;
    public int songHistorySkipped;
    public int recordingSchedulesAdded;
    public int recordingSchedulesSkipped;
    public boolean credentialsIncluded;
    public boolean credentialsRestored;

    /** The number of restored or exported entries that matter to the user. */
    public int totalAdded() {
        return favouritesAdded + listeningHistoryAdded + stationsAdded + foldersAdded
                + songHistoryAdded + recordingSchedulesAdded;
    }
}
