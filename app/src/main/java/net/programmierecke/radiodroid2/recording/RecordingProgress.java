package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;

import java.util.Locale;

/**
 * The progress of a running recording.
 *
 * <p>The class has no Android dependency, so the rules of the progress can be
 * checked in a unit test.</p>
 */
public final class RecordingProgress {

    private RecordingProgress() {
    }

    /**
     * The time that a recording runs, as a readable duration.
     *
     * <p>Below an hour the duration is written as "mm:ss", above an hour as
     * "h:mm:ss".</p>
     *
     * @param elapsedMillis how long the recording runs, in milliseconds. A
     *                      negative value is treated as zero.
     * @return the duration, for example "00:42" or "1:02:03".
     */
    @NonNull
    public static String formatDuration(long elapsedMillis) {
        final long elapsed = Math.max(0L, elapsedMillis);

        final long totalSeconds = elapsed / 1000L;
        final long hours = totalSeconds / 3600L;
        final long minutes = (totalSeconds % 3600L) / 60L;
        final long seconds = totalSeconds % 60L;

        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }

        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }
}
