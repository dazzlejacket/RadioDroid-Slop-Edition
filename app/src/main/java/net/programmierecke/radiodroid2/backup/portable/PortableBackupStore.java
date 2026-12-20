package net.programmierecke.radiodroid2.backup.portable;

import androidx.annotation.NonNull;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Names and prunes the automatic local backups.
 *
 * <p>The file names are ordered by their text, so the pruning rule does not
 * depend on file times that a backup tool or a file system can change.</p>
 */
public final class PortableBackupStore {

    public static final String DIRECTORY = "portable_backups";
    public static final String EXTENSION = ".rdbackup";
    public static final int DEFAULT_KEEP = 5;
    public static final int MAX_KEEP = 50;

    private PortableBackupStore() {
    }

    /** The directory of the automatic backups inside the files of the app. */
    @NonNull
    public static File directory(@NonNull File filesDir) {
        return new File(filesDir, DIRECTORY);
    }

    /** The ordered file name of a backup of a moment. */
    @NonNull
    public static String fileNameFor(long timeMillis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return "radiodroid-" + format.format(new Date(timeMillis)) + EXTENSION;
    }

    /** A clamped retention count. */
    public static int clampKeep(int keep) {
        if (keep < 1) {
            return 1;
        }
        return Math.min(keep, MAX_KEEP);
    }

    /**
     * Removes the oldest automatic backups until {@code keep} are left.
     *
     * @return the number of files that were removed.
     */
    public static int prune(@NonNull File directory, int keep) {
        List<File> backups = backups(directory);
        int wanted = clampKeep(keep);
        int removed = 0;
        for (int i = 0; i < backups.size() - wanted; i++) {
            if (backups.get(i).delete()) {
                removed++;
            }
        }
        return removed;
    }

    /** The automatic backups of the directory, the oldest first. */
    @NonNull
    public static List<File> backups(@NonNull File directory) {
        File[] files = directory.listFiles();
        List<File> backups = new ArrayList<>();
        if (files == null) {
            return backups;
        }
        List<String> names = new ArrayList<>();
        for (File file : files) {
            if (file.isFile() && file.getName().startsWith("radiodroid-")
                    && file.getName().endsWith(EXTENSION)) {
                names.add(file.getName());
            }
        }
        String[] sorted = names.toArray(new String[0]);
        Arrays.sort(sorted);
        for (String name : sorted) {
            backups.add(new File(directory, name));
        }
        return backups;
    }
}
