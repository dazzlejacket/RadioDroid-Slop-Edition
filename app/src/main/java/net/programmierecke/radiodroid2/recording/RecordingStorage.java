package net.programmierecke.radiodroid2.recording;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.Utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Where the recordings of the app are written.
 *
 * <p>On Android 10 and later the files go through MediaStore, so that the
 * system knows about them and the user can find them. On the older systems
 * the files are written into the folder of the music.</p>
 *
 * <p>One decision lives here: which permission the app really needs. A file
 * that the app writes itself does not need a permission on Android 10 and
 * later, because the app may always write its own media. Only the older
 * systems need the permission to write.</p>
 */
public final class RecordingStorage {

    private static final String TAG = "RecordingStorage";

    /** The folder in the music of the device that holds the recordings. */
    public static final String RECORDINGS_FOLDER = "Recordings";

    /**
     * How many bytes a recording needs at least, so that a recording does
     * not run into the end of the storage after a few seconds.
     */
    public static final long MINIMUM_FREE_BYTES = 10L * 1024L * 1024L;

    /**
     * The name of the file where the list of the open entries is kept.
     *
     * <p>The file is its own, so that the list of the entries does not mix
     * with the settings of the user.</p>
     */
    private static final String JOURNAL_FILE = "recording_journal";

    /**
     * The key of the list of the open entries.
     */
    private static final String JOURNAL_KEY = "pending_uris";

    private RecordingStorage() {
    }

    /**
     * The place a recording is written to.
     */
    public static final class Target {
        /** The stream that the bytes go into. */
        public final OutputStream stream;
        /** The entry of MediaStore, when the system holds the file. */
        public final Uri uri;
        /** The file, when the app holds the file itself. */
        public final File file;

        Target(@NonNull OutputStream stream, @Nullable Uri uri, @Nullable File file) {
            this.stream = stream;
            this.uri = uri;
            this.file = file;
        }
    }

    /**
     * Whether the app may write a recording.
     *
     * <p>On Android 10 and later the app may always write a file of its own,
     * so no permission is needed. On the older systems the app needs the
     * permission to write.</p>
     *
     * @param context the context of the app.
     * @return true when a recording may be written.
     */
    public static boolean hasRecordingPermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The app writes its own media, and that needs no permission.
            return true;
        }
        return Utils.hasPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
    }

    /**
     * The permissions that the app needs to write a recording.
     *
     * @return the permissions, empty when none are needed.
     */
    @NonNull
    public static String[] getRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The app writes its own media, and that needs no permission.
            return new String[]{};
        }
        return new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE};
    }

    /**
     * Whether there is room on the device for a recording.
     *
     * @param context the context of the app.
     * @return true when the device has room.
     */
    public static boolean hasFreeSpace(@NonNull Context context) {
        try {
            final File probe = context.getExternalFilesDir(null);
            if (probe == null) {
                // Without a place to ask, the recording is let go.
                return false;
            }
            final StatFs stat = new StatFs(probe.getAbsolutePath());
            return stat.getAvailableBytes() >= MINIMUM_FREE_BYTES;
        } catch (Exception e) {
            AppLog.w(TAG, "The free space of the device could not be read: " + e.getMessage());
            return false;
        }
    }

    /**
     * Makes the place a recording is written to.
     *
     * @param context  the context of the app.
     * @param fileName the name of the file, with its extension.
     * @param mimeType the type of the file.
     * @return the place.
     * @throws IOException when the place could not be made.
     */
    @NonNull
    public static Target create(@NonNull Context context, @NonNull String fileName,
                                @NonNull String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return createWithMediaStore(context, fileName, mimeType);
        }
        return createWithFiles(context, fileName, mimeType);
    }

    /**
     * Creates the cue sheet of a recording. MediaStore refuses text/plain in
     * the audio collection and refuses the Music folder in the files
     * collection, so Android 10 and later keep the sheet in the recordings
     * folder of Documents. The timeline reader finds it by its name.
     */
    private static Target createSideCar(@NonNull Context context, @NonNull String fileName,
                                        @NonNull String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return createSideCarWithMediaStore(context, fileName, mimeType);
        }
        return createWithFiles(context, fileName, mimeType);
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private static Target createSideCarWithMediaStore(@NonNull Context context,
                                                      @NonNull String fileName,
                                                      @NonNull String mimeType) throws IOException {
        final ContentResolver resolver = context.getContentResolver();
        final Uri collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        final ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOCUMENTS + "/" + RECORDINGS_FOLDER);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        final Uri uri;
        try {
            uri = resolver.insert(collection, values);
        } catch (RuntimeException e) {
            throw new IOException("The cue sheet could not be made: " + fileName, e);
        }
        if (uri == null) {
            throw new IOException("The cue sheet could not be made: " + fileName);
        }
        final OutputStream stream = resolver.openOutputStream(uri);
        if (stream == null) {
            resolver.delete(uri, null, null);
            throw new IOException("The cue sheet could not be opened: " + fileName);
        }
        // The sidecar is written and finalized immediately; it is not a
        // pending recording and must not be published as one after a crash.
        return new Target(stream, uri, null);
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private static Target createWithMediaStore(@NonNull Context context, @NonNull String fileName,
                                               @NonNull String mimeType) throws IOException {
        final ContentResolver resolver = context.getContentResolver();

        // MediaStore keeps the audio and the video apart, and it refuses an
        // entry whose type does not fit the collection. A recording of a
        // transport stream has the type "video/mp2t", so it belongs into the
        // collection of the video.
        final RecordingMediaKind kind = RecordingMediaKind.of(mimeType);
        final Uri collection = collectionOf(kind);

        final ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePathOf(kind));
        // While the recording runs, the file is not shown to the other apps.
        // A recording that fails is thrown away, and never shows up.
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        final Uri uri;
        try {
            uri = resolver.insert(collection, values);
        } catch (RuntimeException e) {
            // MediaStore says no with an exception of its own when the type
            // does not fit the collection. The recording must not take the
            // app down with it.
            throw new IOException("The entry of the recording could not be made: " + fileName, e);
        }
        if (uri == null) {
            throw new IOException("The entry of the recording could not be made: " + fileName);
        }

        final OutputStream stream = resolver.openOutputStream(uri);
        if (stream == null) {
            // The entry exists, but nothing can be written into it.
            resolver.delete(uri, null, null);
            throw new IOException("The file of the recording could not be opened: " + fileName);
        }

        final Target target = new Target(stream, uri, null);
        // The entry is open, and it is written down, so that the app can
        // publish it when it dies before the recording is finished.
        rememberPending(context, target);

        return target;
    }

    /**
     * The collection of MediaStore that a kind of recording belongs to.
     *
     * @param kind the kind of the recording.
     * @return the collection.
     */
    @RequiresApi(api = Build.VERSION_CODES.Q)
    @NonNull
    public static Uri collectionOf(@NonNull RecordingMediaKind kind) {
        if (kind.isVideo()) {
            return MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        }
        return MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
    }

    /**
     * The folder in which a kind of recording is kept.
     *
     * <p>MediaStore only lets the collection of the video keep its files in
     * the folders DCIM, Movies and Pictures. A recording of a transport
     * stream is therefore kept in Movies, and the recordings of the audio in
     * Music. The app reads both collections, so that the list of the
     * recordings shows all of them.</p>
     *
     * @param kind the kind of the recording.
     * @return the path of the folder, relative to the storage of the device.
     */
    @NonNull
    public static String relativePathOf(@NonNull RecordingMediaKind kind) {
        if (kind.isVideo()) {
            return Environment.DIRECTORY_MOVIES + "/" + RECORDINGS_FOLDER;
        }
        return Environment.DIRECTORY_MUSIC + "/" + RECORDINGS_FOLDER;
    }

    private static Target createWithFiles(@NonNull Context context, @NonNull String fileName,
                                          @NonNull String mimeType)
            throws IOException {
        final File folder = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MUSIC), RECORDINGS_FOLDER);
        if (!folder.exists() && !folder.mkdirs() && !folder.isDirectory()) {
            throw new IOException("The folder of the recordings could not be made: " + folder);
        }

        final File file = new File(folder, fileName);
        return new Target(new FileOutputStream(file), null, file);
    }

    /**
     * Publishes the recordings that were cut short.
     *
     * <p>When the app dies while a recording runs, the entry of the recording
     * stays marked as pending, and the audio would be lost: the entry is not
     * shown in the list, and the file keeps the name of a pending file. The
     * entries that the app owns and that are still pending are published, so
     * that the user keeps the audio that was recorded.</p>
     *
     * <p>Two ways lead to those entries. The journal holds the entries that
     * the app has opened itself, and it is the sure way. The search in
     * MediaStore finds the entries that the app has lost track of, for
     * example when it died between the making of the entry and the writing
     * down of the entry.</p>
     *
     * @param context the context of the app.
     * @return how many recordings were published.
     */
    @RequiresApi(api = Build.VERSION_CODES.Q)
    public static int publishPendingEntries(@NonNull Context context) {
        int published = publishFromJournal(context);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            published += publishFromMediaStoreOnRAndLater(context);
        } else {
            published += publishFromMediaStoreBeforeR(context);
        }

        return published;
    }

    /**
     * Publishes the entries that the app has written down.
     *
     * <p>The journal is the sure way: the app knows every entry that it has
     * opened, and it does not need to ask the system for them.</p>
     *
     * @param context the context of the app.
     * @return how many recordings were published.
     */
    private static int publishFromJournal(@NonNull Context context) {
        final RecordingJournal journal = journalOf(context);

        int published = 0;
        for (String uri : journal.pendingUris()) {
            final Uri entry = Uri.parse(uri);

            final ContentValues values = new ContentValues();
            values.put(MediaStore.Audio.Media.IS_PENDING, 0);

            try {
                final int updated = context.getContentResolver().update(entry, values, null, null);
                if (updated > 0) {
                    published++;
                    AppLog.i(TAG, "A recording that was cut short is published: " + uri);
                }
                // The entry is not there any more, so it is not kept in the
                // journal either.
                journal.forget(uri);
            } catch (Exception e) {
                // The entry stays in the journal, so that the next start of
                // the app tries again and the audio is not lost.
                AppLog.e(TAG, "The recording that was cut short could not be published: " + uri, e);
            }
        }
        return published;
    }

    /**
     * Publishes the pending entries that the app has lost track of.
     *
     * <p>Since Android 11 a query shows the pending entries only when it
     * asks for them. Without that word the search finds nothing, and the
     * recordings that were cut short would be lost.</p>
     *
     * @param context the context of the app.
     * @return how many recordings were published.
     */
    @RequiresApi(api = Build.VERSION_CODES.R)
    private static int publishFromMediaStoreOnRAndLater(@NonNull Context context) {
        int published = 0;
        // The recordings are in the collection of the audio and in the
        // collection of the video: a recording of a transport stream has the
        // type "video/mp2t" and may not be put into the collection of the
        // audio.
        for (RecordingMediaKind kind : RecordingMediaKind.values()) {
            final Bundle queryArgs = new Bundle();
            queryArgs.putBoolean(MediaStore.QUERY_ARG_MATCH_PENDING, true);
            queryArgs.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, pendingSelection());
            queryArgs.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                    pendingSelectionArgs(kind));

            try (android.database.Cursor cursor = context.getContentResolver().query(
                    collectionOf(kind),
                    pendingProjection(),
                    queryArgs,
                    null)) {
                published += publishEntries(context, collectionOf(kind), cursor);
            } catch (Exception e) {
                AppLog.e(TAG, "The recordings that were cut short could not be found.", e);
            }
        }
        return published;
    }

    /**
     * Publishes the pending entries that the app has lost track of.
     *
     * <p>Before Android 11 the app sees its own pending entries by itself.</p>
     *
     * @param context the context of the app.
     * @return how many recordings were published.
     */
    @RequiresApi(api = Build.VERSION_CODES.Q)
    private static int publishFromMediaStoreBeforeR(@NonNull Context context) {
        int published = 0;
        for (RecordingMediaKind kind : RecordingMediaKind.values()) {
            try (android.database.Cursor cursor = context.getContentResolver().query(
                    collectionOf(kind),
                    pendingProjection(),
                    pendingSelection(),
                    pendingSelectionArgs(kind),
                    null)) {
                published += publishEntries(context, collectionOf(kind), cursor);
            } catch (Exception e) {
                AppLog.e(TAG, "The recordings that were cut short could not be found.", e);
            }
        }
        return published;
    }

    /**
     * The columns that the search of the pending entries needs.
     */
    @NonNull
    private static String[] pendingProjection() {
        return new String[]{
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
        };
    }

    /**
     * The search of the pending entries of the app.
     */
    @NonNull
    private static String pendingSelection() {
        return "(" + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?)"
                + " AND " + MediaStore.MediaColumns.IS_PENDING + " = 1";
    }

    /**
     * The words of the search of the pending entries.
     *
     * @param kind the kind of the recording whose collection is searched.
     * @return the words.
     */
    @NonNull
    private static String[] pendingSelectionArgs(@NonNull RecordingMediaKind kind) {
        return new String[]{"%" + relativePathOf(kind) + "%"};
    }

    /**
     * Publishes the entries that the search found.
     *
     * @param context the context of the app.
     * @param cursor  the entries.
     * @return how many recordings were published.
     */
    private static int publishEntries(@NonNull Context context, @NonNull Uri collection,
                                      @Nullable android.database.Cursor cursor) {
        final java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
        final java.util.ArrayList<String> names = new java.util.ArrayList<>();
        final java.util.ArrayList<String> paths = new java.util.ArrayList<>();

        if (cursor != null) {
            final int idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            final int nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            final int dataColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATA);
            while (cursor.moveToNext()) {
                uris.add(ContentUris.withAppendedId(collection, cursor.getLong(idColumn)));
                names.add(cursor.getString(nameColumn));
                paths.add(dataColumn >= 0 ? cursor.getString(dataColumn) : null);
            }
        }

        int published = 0;
        for (int i = 0; i < uris.size(); i++) {
            final String path = paths.get(i);

            if (path != null && !new File(path).exists()) {
                // The file is gone, so the entry is a leftover of a recording
                // that was taken away. It is thrown away, so that the list of
                // the recordings holds no broken entry.
                try {
                    context.getContentResolver().delete(uris.get(i), null, null);
                    AppLog.i(TAG, "A leftover of a recording was thrown away: " + names.get(i));
                } catch (Exception e) {
                    AppLog.e(TAG, "The leftover of a recording could not be thrown away.", e);
                }
                continue;
            }

            final ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            try {
                if (context.getContentResolver().update(uris.get(i), values, null, null) > 0) {
                    published++;
                    AppLog.i(TAG, "A recording that was cut short is published: " + names.get(i));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "The recording that was cut short could not be published.", e);
            }
        }
        return published;
    }

    /**
     * The list of the entries that the app has left open.
     *
     * @param context the context of the app.
     * @return the list.
     */
    @NonNull
    private static RecordingJournal journalOf(@NonNull Context context) {
        final SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(JOURNAL_FILE, Context.MODE_PRIVATE);

        return new RecordingJournal(new RecordingJournal.Store() {
            @Override
            public String[] read() {
                final Set<String> uris = preferences.getStringSet(JOURNAL_KEY, null);
                if (uris == null) {
                    return new String[0];
                }
                return uris.toArray(new String[0]);
            }

            @Override
            public void write(String[] uris) {
                preferences.edit()
                        .putStringSet(JOURNAL_KEY, new LinkedHashSet<>(Arrays.asList(uris)))
                        .apply();
            }
        });
    }

    /**
     * Writes down that the entry of a recording is open.
     *
     * @param context the context of the app.
     * @param target  the place the recording is written to.
     */
    public static void rememberPending(@NonNull Context context, @Nullable Target target) {
        if (target == null || target.uri == null) {
            return;
        }
        journalOf(context).remember(target.uri.toString());
    }

    /**
     * Writes a file next to a recording.
     *
     * <p>The list of the songs of a recording is written into a file of its
     * own, next to the file of the recording. The file goes through the
     * media of the system like every other file of the app, so that the user
     * finds it in the folder of the recordings, and the entry is finished at
     * once, so that the other apps see it.</p>
     *
     * <p>A file that cannot be written is not a reason to lose the
     * recording: the error is written into the log, the entry is thrown
     * away, and the recording itself is kept.</p>
     *
     * @param context  the context of the app.
     * @param fileName the name of the file, with its extension.
     * @param mimeType the type of the file.
     * @param text     the content of the file.
     * @return true when the file was written.
     */
    public static boolean writeASideCarFile(@NonNull Context context, @NonNull String fileName,
                                             @NonNull String mimeType, @NonNull String text) {
        Target target = null;
        try {
            target = createSideCar(context, fileName, mimeType);
            final OutputStream stream = target.stream;
            if (stream == null) {
                throw new IOException("the file could not be opened: " + fileName);
            }
            stream.write(text.getBytes(StandardCharsets.UTF_8));
            stream.flush();
            stream.close();
            finalizeEntry(context, target);
            return true;
        } catch (IOException | RuntimeException failure) {
            AppLog.w(TAG, "The file next to the recording could not be written: "
                    + failure.getMessage());
            if (target != null) {
                discardEntry(context, target);
            }
            return false;
        }
    }

    /**
 * Writes down what is known about a recording.
     *
     * <p>The name of the recording, the name of the artist and the length of
     * it are written into the collection of the media of the system, so that
     * the apps of the music show the recording with its name and its
     * length.</p>
     *
     * @param context        the context of the app.
     * @param target         the place the recording is written to.
     * @param title          the name of the recording.
     * @param artist         the name of the artist of the recording.
     * @param album          the name of the album of the recording.
     * @param durationMillis the length of the recording.
     */
    public static void describeTheEntry(@NonNull Context context, @NonNull Target target,
                                         @Nullable String title, @Nullable String artist,
                                         @Nullable String album, long durationMillis) {
        if (target.uri == null) {
            return;
        }
        try {
            final ContentValues values = new ContentValues();
            if (title != null && !title.isEmpty()) {
                values.put(MediaStore.Audio.Media.TITLE, title);
            }
            if (artist != null && !artist.isEmpty()) {
                values.put(MediaStore.Audio.Media.ARTIST, artist);
            }
            if (album != null && !album.isEmpty()) {
                values.put(MediaStore.Audio.Media.ALBUM, album);
            }
            if (durationMillis > 0L) {
                values.put(MediaStore.Audio.Media.DURATION, durationMillis);
            }
            if (values.size() == 0) {
                return;
            }
            context.getContentResolver().update(target.uri, values, null, null);
        } catch (Exception failure) {
            // The name of a recording in the collection of the media is a
            // comfort, not a necessity. The recording itself is kept.
            AppLog.w(TAG, "The description of the recording could not be written: "
                    + failure.getMessage());
        }
    }

    /**
     * Writes down that the entry of a recording is not open any more.
     *
     * @param context the context of the app.
     * @param target  the place the recording is written to.
     */
    public static void forgetPending(@NonNull Context context, @Nullable Target target) {
        if (target == null || target.uri == null) {
            return;
        }
        journalOf(context).forget(target.uri.toString());
    }

    /**
     * Finishes a recording, so that the other apps can see the file.
     *
     * @param context the context of the app.
     * @param target  the place the recording was written to.
     */
    public static void finalizeEntry(@NonNull Context context, @NonNull Target target) {
        if (target.uri == null) {
            return;
        }

        try {
            final ContentValues values = new ContentValues();
            values.put(MediaStore.Audio.Media.IS_PENDING, 0);

            final int updated = context.getContentResolver()
                    .update(target.uri, values, null, null);

            if (updated <= 0) {
                AppLog.w(TAG, "The entry of the recording could not be finished.");
            }
        } catch (Exception e) {
            AppLog.e(TAG, "The entry of the recording could not be finished.", e);
        }

        // The entry is not open any more, so it does not have to be
        // published later.
        forgetPending(context, target);
    }

    /**
     * Throws a recording away.
     *
     * <p>A recording that failed leaves a file behind that no app can read.
     * The file is thrown away here, so that it does not lie in the list of
     * the recordings.</p>
     *
     * @param context the context of the app.
     * @param target  the place the recording was written to.
     */
    public static void discardEntry(@NonNull Context context, @NonNull Target target) {
        closeQuietly(target.stream);

        if (target.uri != null) {
            try {
                context.getContentResolver().delete(target.uri, null, null);
            } catch (Exception e) {
                AppLog.e(TAG, "The file of the failed recording could not be thrown away.", e);
            }
            // The entry is gone, so it does not have to be published later.
            forgetPending(context, target);
            return;
        }

        if (target.file != null && target.file.exists()) {
            // The result is not read: the file is in the music of the device.
            target.file.delete();
        }
    }

    /**
     * Closes a stream, without letting an error stop the caller.
     */
    public static void closeQuietly(@Nullable OutputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.flush();
            stream.close();
        } catch (IOException e) {
            AppLog.w(TAG, "The file of the recording could not be closed: " + e.getMessage());
        }
    }

    /**
     * The folder in the music of the device that holds the recordings.
     */
    @NonNull
    public static String getRecordDirectory() {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                + "/" + RECORDINGS_FOLDER;
    }
}
