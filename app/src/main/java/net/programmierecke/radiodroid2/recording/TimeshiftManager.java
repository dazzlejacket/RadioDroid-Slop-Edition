package net.programmierecke.radiodroid2.recording;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.utils.PreferenceValues;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;

/**
 * The buffer of the time shift, and the saving of a part of it.
 *
 * <p>The buffer holds the last minutes of the stream that is played. The
 * user can save a part of it as a file, which is a real recording of the
 * station.</p>
 *
 * <p>The bytes that go into the buffer are the bytes of the audio, without
 * the metadata of the stream. They are the same bytes that a recording
 * writes into its file, so a part of the buffer is saved without being
 * changed.</p>
 *
 * <p>The buffer belongs to one station. When the station changes, the buffer
 * is emptied, so that a saved part cannot carry two stations.</p>
 */
public class TimeshiftManager {

    private static final String TAG = "Timeshift";

    /** The setting that says how long the buffer keeps the stream. */
    public static final String PREF_WINDOW_MINUTES = "settings_timeshift_minutes";

    /** How long the buffer keeps the stream, when the user says nothing. */
    public static final int DEFAULT_WINDOW_MINUTES = 5;

    private final Context context;
    private final Object lock = new Object();

    private TimeshiftSpool spool;
    private int windowMinutes = -1;

    public TimeshiftManager(@NonNull Context context) {
        this.context = context.getApplicationContext();
    }

    /**
     * The buffer of the time shift of the app.
     *
     * @param context the context of the app.
     * @return the buffer, or null when the app is not the app of this
     *         workspace.
     */
    @Nullable
    public static TimeshiftManager get(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        final Context app = context.getApplicationContext();
        if (app instanceof RadioDroidApp) {
            return ((RadioDroidApp) app).getTimeshiftManager();
        }
        return null;
    }

    /**
     * How many minutes the buffer keeps the stream.
     */
    public int getWindowMinutes() {
        synchronized (lock) {
            return readWindowMinutes();
        }
    }

    /**
     * Whether the buffer is switched on.
     */
    public boolean isEnabled() {
        return getWindowMinutes() > 0;
    }

    /**
     * Puts the bytes of the stream into the buffer.
     *
     * <p>The call comes from the thread that reads the stream, so it must be
     * quick.</p>
     *
     * @param data   the bytes of the audio.
     * @param offset the first byte.
     * @param length how many bytes.
     * @throws IOException when the bytes could not be written.
     */
    public void append(@NonNull byte[] data, int offset, int length) throws IOException {
        final TimeshiftSpool current;
        synchronized (lock) {
            current = ensureSpool();
            if (current == null) {
                return;
            }
        }
        current.append(data, offset, length);
    }

    /**
     * Throws the buffer away, because another station is played.
     */
    public void reset() {
        synchronized (lock) {
            if (spool != null) {
                spool.reset();
            }
        }
    }

    /**
     * How much of the stream the buffer holds, in milliseconds.
     */
    public long getBufferedMillis() {
        final TimeshiftSpool current;
        synchronized (lock) {
            current = ensureSpool();
        }
        return (current == null) ? 0L : current.getBufferedMillis();
    }

    /**
     * How many bytes the buffer holds.
     */
    public long getBufferedBytes() {
        final TimeshiftSpool current;
        synchronized (lock) {
            current = ensureSpool();
        }
        return (current == null) ? 0L : current.getBufferedBytes();
    }

    /**
     * Saves the last seconds of the stream as a file.
     *
     * <p>The clip is never longer than the buffer really holds. The bytes
     * are copied out of the buffer without holding the lock of the buffer, so
     * that the playback does not stutter while the clip is written.</p>
     *
     * @param durationMillis how long the clip should be.
     * @param stationName    the name of the station, for the name of the file.
     * @return the clip that was saved, or null when the buffer held nothing.
     * @throws IOException when the file could not be written.
     */
    @Nullable
    public TimeshiftClip saveClip(long durationMillis, @NonNull String stationName)
            throws IOException {
        final TimeshiftSpool current;
        synchronized (lock) {
            current = ensureSpool();
        }
        if (current == null) {
            return null;
        }

        final TimeshiftSnapshot snapshot = current.snapshot(durationMillis);
        try {
            if (snapshot.isEmpty()) {
                return null;
            }

            final byte[] head = readHead(snapshot);
            final AudioContainer container = detectContainer(head);
            if (!container.isKnown()) {
                AppLog.e(TAG, "The format of the stream could not be read. The buffer holds "
                        + snapshot.getSlices().size() + " parts and "
                        + snapshot.getTotalBytes() + " bytes. The first bytes of the part are: "
                        + describeBytes(head));
                throw new IOException("The format of the stream could not be read, so the "
                        + "part of the stream cannot be saved.");
            }

            final String fileName = buildClipName(stationName, snapshot.getDurationMillis(), container);
            final RecordingStorage.Target target =
                    RecordingStorage.create(context, fileName, container.getMimeType());

            long written;
            try {
                written = writeClip(snapshot, head, container, target.stream);
                target.stream.flush();
            } catch (IOException | RuntimeException e) {
                // A file that failed must not stay behind as a broken entry.
                RecordingStorage.discardEntry(context, target);
                throw e;
            }

            RecordingStorage.finalizeEntry(context, target);

            AppLog.i(TAG, "A part of the stream was saved: " + fileName + ", " + written
                    + " bytes, " + (written * 8 / 1000) + " kbit/s");

            return new TimeshiftClip(fileName, target.uri, target.file, written,
                    snapshot.getDurationMillis(), container);
        } finally {
            current.release(snapshot);
        }
    }

    /**
     * Writes the bytes of the clip into the file.
     *
     * <p>The rule of the beginning of the frame lives in
     * {@link TimeshiftHead}, which has no Android dependency, so that it can
     * be checked in a unit test.</p>
     */
    private long writeClip(@NonNull TimeshiftSnapshot snapshot, @NonNull byte[] head,
                           @NonNull AudioContainer container, @NonNull OutputStream out)
            throws IOException {
        return TimeshiftHead.write(snapshot, head, container, out);
    }

    /**
     * Reads the first bytes of the clip, to find out what the stream carries.
     */
    @NonNull
    private byte[] readHead(@NonNull TimeshiftSnapshot snapshot) throws IOException {
        for (TimeshiftSnapshot.Slice slice : snapshot.getSlices()) {
            AppLog.i(TAG, "The part of the buffer: " + slice.file.getName() + " at the byte "
                    + slice.fileOffset + ", " + slice.length + " bytes belong to the clip, the file holds "
                    + slice.file.length() + " bytes");
        }

        return TimeshiftHead.read(snapshot);
    }

    /**
     * The bytes of the head, as they are written in the log.
     *
     * <p>The log of the app goes through the redactor, so that no name of the
     * user and no address of a stream is in it. The bytes of the audio carry
     * none of that, so they may be written.</p>
     *
     * @param head the bytes.
     * @return the bytes as a text.
     */
    @NonNull
    private static String describeBytes(@NonNull byte[] head) {
        final StringBuilder text = new StringBuilder();
        final int count = Math.min(16, head.length);

        for (int i = 0; i < count; i++) {
            if (i > 0) {
                text.append(' ');
            }
            text.append(String.format(Locale.US, "%02x", head[i]));
        }

        if (head.length > count) {
            text.append(" ...");
        }

        return text.toString();
    }

    /**
     * The container of the bytes of the stream.
     */
    @NonNull
    private AudioContainer detectContainer(@NonNull byte[] head) {
        return TimeshiftHead.container(head);
    }

    /**
     * The name of the file of a saved part of the stream.
     *
     * <p>The name carries the station and the time, so that the file can be
     * found again. It carries the length of the part as well, so that the
     * parts of one station can be told apart.</p>
     */
    @NonNull
    private String buildClipName(@NonNull String stationName, long durationMillis,
                                 @NonNull AudioContainer container) {
        final java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        final java.text.SimpleDateFormat timeFormat =
                new java.text.SimpleDateFormat("HH-mm", Locale.US);
        final long now = System.currentTimeMillis();

        final String station = net.programmierecke.radiodroid2.Utils.sanitizeName(stationName);
        final String safeStation = station.isEmpty() ? "Radio" : station;
        final String length = formatClipLength(durationMillis);

        return String.format(Locale.US, "%s - %s - %s - %s.%s",
                safeStation,
                dateFormat.format(new java.util.Date(now)),
                timeFormat.format(new java.util.Date(now)),
                length,
                container.getExtension());
    }

    /**
     * The length of a clip, as it is written into the name of the file.
     *
     * <p>A clip of whole minutes is named after the minutes, so that the
     * parts of one station can be told apart. A shorter clip carries the
     * minutes and the seconds, so that the name does not lie about it.</p>
     */
    @NonNull
    private String formatClipLength(long durationMillis) {
        final long millis = Math.max(0L, durationMillis);
        if (millis % 60_000L == 0L) {
            return String.format(Locale.US, "%d min", millis / 60_000L);
        }
        return String.format(Locale.US, "%d:%02d", millis / 60_000L, (millis / 1000L) % 60L);
    }

    /**
     * The buffer, made when it is not there yet.
     *
     * @return the buffer, or null when the buffer is switched off.
     */
    @Nullable
    private TimeshiftSpool ensureSpool() {
        final int minutes = readWindowMinutes();
        if (minutes <= 0) {
            if (spool != null) {
                spool.close();
                spool = null;
            }
            return null;
        }

        if (spool == null || windowMinutes != minutes) {
            if (spool != null) {
                spool.close();
            }
            spool = TimeshiftSpool.create(context.getCacheDir(), minutes * 60_000L);
            windowMinutes = minutes;
            AppLog.i(TAG, "The buffer of the time shift keeps " + minutes + " minutes.");
        }

        return spool;
    }

    /**
     * The setting that says how long the buffer keeps the stream.
     */
    private int readWindowMinutes() {
        try {
            // The setting is written by a list, which writes a text.
            return PreferenceValues.getInt(
                    PreferenceManager.getDefaultSharedPreferences(context),
                    PREF_WINDOW_MINUTES, DEFAULT_WINDOW_MINUTES);
        } catch (Exception e) {
            return DEFAULT_WINDOW_MINUTES;
        }
    }

    /**
     * A part of the stream that was saved.
     */
    public static final class TimeshiftClip {
        /** The name of the file. */
        public final String fileName;
        /** The entry of MediaStore, when the system holds the file. */
        public final Uri uri;
        /** The file, when the app holds the file itself. */
        public final File file;
        /** How many bytes the file holds. */
        public final long bytes;
        /** How long the part of the stream is. */
        public final long durationMillis;
        /** The container the file has. */
        public final AudioContainer container;

        TimeshiftClip(@NonNull String fileName, @Nullable Uri uri, @Nullable File file,
                      long bytes, long durationMillis, @NonNull AudioContainer container) {
            this.fileName = fileName;
            this.uri = uri;
            this.file = file;
            this.bytes = bytes;
            this.durationMillis = durationMillis;
            this.container = container;
        }
    }
}
