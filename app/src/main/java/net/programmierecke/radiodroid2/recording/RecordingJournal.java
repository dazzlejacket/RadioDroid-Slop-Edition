package net.programmierecke.radiodroid2.recording;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The list of the entries of MediaStore that the app has left open.
 *
 * <p>While a recording runs, the entry of the file stays marked as pending,
 * so that no other app sees a half written file. When the app dies while the
 * recording runs, that entry stays pending and the audio would be lost: the
 * entry is not shown in the list of the recordings, and the file keeps the
 * name that a pending file has.</p>
 *
 * <p>The app therefore writes down which entries it has left open. When the
 * app starts, it reads the list and publishes those entries, so that the user
 * keeps what was recorded.</p>
 *
 * <p>The class holds nothing of Android, so that the rule can be checked in a
 * unit test.</p>
 */
public final class RecordingJournal {

    /**
     * Where the list is kept.
     */
    public interface Store {
        /**
         * The entries that are written down.
         *
         * @return the entries, an empty array when nothing is written down.
         */
        String[] read();

        /**
         * Writes the entries down.
         *
         * @param uris the entries.
         */
        void write(String[] uris);
    }

    private final Store store;

    public RecordingJournal(@androidx.annotation.NonNull Store store) {
        this.store = store;
    }

    /**
     * Writes down that an entry is open.
     *
     * @param uri the entry.
     */
    public void remember(String uri) {
        if (uri == null || uri.isEmpty()) {
            return;
        }
        final LinkedHashSet<String> uris = read();
        if (uris.add(uri)) {
            store.write(toArray(uris));
        }
    }

    /**
     * Writes down that an entry is not open any more.
     *
     * @param uri the entry.
     */
    public void forget(String uri) {
        if (uri == null || uri.isEmpty()) {
            return;
        }
        final LinkedHashSet<String> uris = read();
        if (uris.remove(uri)) {
            store.write(toArray(uris));
        }
    }

    /**
     * The entries that are open.
     *
     * @return the entries.
     */
    public List<String> pendingUris() {
        return new ArrayList<>(read());
    }

    /**
     * Whether the entry is written down.
     *
     * @param uri the entry.
     * @return true when the entry is open.
     */
    public boolean knows(String uri) {
        return uri != null && !uri.isEmpty() && read().contains(uri);
    }

    private LinkedHashSet<String> read() {
        final LinkedHashSet<String> uris = new LinkedHashSet<>();

        final String[] stored = store.read();
        if (stored == null) {
            return uris;
        }

        for (String uri : stored) {
            if (uri != null && !uri.isEmpty()) {
                uris.add(uri);
            }
        }
        return uris;
    }

    private static String[] toArray(LinkedHashSet<String> uris) {
        return uris.toArray(new String[0]);
    }
}
