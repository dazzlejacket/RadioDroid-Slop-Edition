package net.programmierecke.radiodroid2.recording;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import net.programmierecke.radiodroid2.logging.AppLog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The list of the songs of a recording, as it is kept next to the recording.
 *
 * <p>The app writes the list of the songs of a recording as a cue sheet next
 * to the recording, and this class finds that file again and reads it. The
 * file of the recording itself is never changed, so that the recording stays
 * the recording of the station and nothing else.</p>
 */
public final class RecordingTimelineStore {

    private static final String TAG = "RecordingTimelineStore";

    /** The name of the file of the list of the songs. */
    private static final String THE_EXTENSION = ".cue";

    private RecordingTimelineStore() {
        // A class of decisions, not of things.
    }

    /**
     * The name of the file of the list of the songs of a recording.
     *
     * @param recordingName the name of the file of the recording.
     * @return the name of the file of the list of the songs.
     */
    @NonNull
    public static String theNameOfTheFileOfTheSongs(@NonNull String recordingName) {
        return recordingName.endsWith(THE_EXTENSION)
                ? recordingName : recordingName + THE_EXTENSION;
    }

    /**
     * The songs of a recording.
     *
     * @param context         the context of the app.
     * @param recording       the recording.
     * @return the songs of the recording. The list is empty when the
     *         recording has no list of the songs, which is the case for a
     *         recording that was made by hand.
     */
    @NonNull
    public static RecordingTimeline readTheSongs(@NonNull Context context,
                                                 @Nullable DataRecording recording) {
        if (recording == null || recording.Name == null || recording.Name.isEmpty()) {
            return new RecordingTimeline();
        }
        final String name = theNameOfTheFileOfTheSongs(recording.Name);
        final String text = readTheFile(context, name);
        if (text == null) {
            AppLog.d(TAG, "The recording " + recording.Name + " has no list of the songs.");
            return new RecordingTimeline();
        }
        return CueSheetReader.read(text);
    }

    /**
     * The text of the file of the list of the songs.
     *
     * @param context the context of the app.
     * @param name    the name of the file.
     * @return the text of the file, or null when there is no such file.
     */
    @Nullable
    private static String readTheFile(@NonNull Context context, @NonNull String name) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return readFromMediaStore(context, name);
        }
        return readFromTheFolder(name);
    }

    /**
     * Reads the file of the list of the songs out of the collection of the
     * media of the system.
     */
    @RequiresApi(api = Build.VERSION_CODES.Q)
    @Nullable
    private static String readFromMediaStore(@NonNull Context context, @NonNull String name) {
        final ContentResolver resolver = context.getContentResolver();
        final String selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ?";
        final String[] arguments = {name};
        try (Cursor cursor = resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns._ID},
                selection, arguments, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            final long id = cursor.getLong(0);
            final Uri uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
            try (InputStream stream = resolver.openInputStream(uri)) {
                return readTheStream(stream);
            }
        } catch (Exception failure) {
            AppLog.w(TAG, "The list of the songs could not be read: " + failure.getMessage());
            return null;
        }
    }

    /**
     * Reads the file of the list of the songs out of the folder of the
     * recordings, for the phones that are older than the collection of the
     * media.
     */
    @Nullable
    private static String readFromTheFolder(@NonNull String name) {
        final File folder = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MUSIC), RecordingStorage.RECORDINGS_FOLDER);
        final File file = new File(folder, name);
        if (!file.exists()) {
            return null;
        }
        try (InputStream stream = new FileInputStream(file)) {
            return readTheStream(stream);
        } catch (IOException failure) {
            AppLog.w(TAG, "The list of the songs could not be read: " + failure.getMessage());
            return null;
        }
    }

    /**
     * The text of a stream.
     */
    @Nullable
    private static String readTheStream(@Nullable InputStream stream) throws IOException {
        if (stream == null) {
            return null;
        }
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        final byte[] piece = new byte[4096];
        int read = stream.read(piece);
        int total = 0;
        while (read > 0 && total < (1024 * 1024)) {
            buffer.write(piece, 0, read);
            total += read;
            read = stream.read(piece);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
