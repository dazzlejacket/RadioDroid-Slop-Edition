package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * How far an import has come.
 *
 * <p>The user wants to know how many of the picked stations are already
 * written and how many are still to come, and the user wants to be able to
 * stop the import. The counter of the class tells the screen how far the
 * import has come, so that the screen does not have to ask the importer
 * about it.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class ImportProgress {

    /** Told about every station that the import has finished with. */
    public interface Listener {

        /**
         * The import has finished with one more station.
         *
         * @param done  the number of the stations that are done.
         * @param total the number of the stations of the import.
         */
        void onProgress(int done, int total);
    }

    /** The number of the stations of the import. */
    private final int total;

    /** The one that wants to know how far the import has come, may be null. */
    @Nullable
    private final Listener listener;

    /** The number of the stations that the import has finished with. */
    private int done;

    /**
     * Builds the counter of an import.
     *
     * @param total    the number of the stations of the import.
     * @param listener the one that wants to know how far the import has come,
     *                 may be null.
     */
    public ImportProgress(int total, @Nullable Listener listener) {
        this.total = Math.max(total, 0);
        this.listener = listener;
    }

    /** The number of the stations of the import. */
    public int getTotal() {
        return total;
    }

    /** The number of the stations that the import has finished with. */
    public int getDone() {
        return done;
    }

    /** Whether every station of the import is done. */
    public boolean isComplete() {
        return done >= total;
    }

    /**
     * The import has finished with one more station.
     *
     * <p>The listener is told about it, so that the screen can show how far
     * the import has come.</p>
     */
    public void stationDone() {
        done++;
        if (listener != null) {
            listener.onProgress(done, total);
        }
    }
}
