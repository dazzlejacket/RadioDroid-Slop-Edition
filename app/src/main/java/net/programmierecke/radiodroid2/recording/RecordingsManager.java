package net.programmierecke.radiodroid2.recording;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.utils.UiDelivery;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Observable;

/* TODO: Actually have info about recording by storing them in the database and matching with files on disk.
 */
public class RecordingsManager {
    private final static String TAG = "Recordings";
    private final DateFormat dateFormatter = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final DateFormat timeFormatter = new SimpleDateFormat("HH-mm", Locale.US);
    private final Context context;

    /**
     * The handler of the thread of the user interface.
     */
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * The observers of the list of the recordings are called on the thread of
     * the user interface, because they touch the views of the player.
     *
     * <p>The rule that decides on which thread the observers are called lives
     * in {@link UiDelivery}, so that there is one place for it in the app.</p>
     */
    private final UiDelivery uiDelivery = new UiDelivery(
            work -> mainHandler.post(work),
            Looper.getMainLooper().getThread());

    private class RecordingsObservable extends Observable {
        @Override
        public synchronized boolean hasChanged() {
            return true;
        }
    }

    private final Observable savedRecordingsObservable = new RecordingsObservable();

    /**
     * Writes the bytes of the stream into the file of the recording.
     *
     * <p>The first bytes of the stream are kept back until they tell what the
     * stream carries. Only then the file is made, with the name and the type
     * that belong to the stream.</p>
     *
     * <p>A recording that fails leaves nothing behind: the file that was
     * begun is thrown away.</p>
     */
    private class RunningRecordableListener implements RecordableListener {
        private final RunningRecordingInfo runningRecordingInfo;
        private final Recordable recordable;
        private final RecordingHead head = new RecordingHead();
        private final RecordingState state = new RecordingState();
        private boolean targetIsMade;

        /** The number of the bytes of the tag that names the recording. */
        private int tagLength;

        RunningRecordableListener(@NonNull RunningRecordingInfo runningRecordingInfo,
                                   @NonNull Recordable recordable) {
            this.runningRecordingInfo = runningRecordingInfo;
            this.recordable = recordable;
        }

        @Override
        public void onBytesAvailable(byte[] buffer, int offset, int length) {
            if (!state.acceptsBytes()) {
                // The recording has ended. The bytes that still arrive belong
                // to the stream and not to the recording, and the file of the
                // recording is closed. They must not throw the recording away.
                return;
            }
            try {
                if (!targetIsMade) {
                    // The bytes that are held back decide what the stream
                    // carries. Only they are taken; the rest of this piece
                    // is written after the head, so that no byte is written
                    // twice and no byte is left out.
                    final int taken = head.take(buffer, offset, length);

                    if (!head.isFull()) {
                        // There are not enough bytes yet to tell what the
                        // stream carries. The bytes wait for the next ones.
                        return;
                    }

                    makeTarget(AudioContainerSniffer.sniffFirstFrame(head.bytes(), 0, head.length()));
                    writeHead();
                    writeRest(buffer, offset, length, taken);
                    return;
                }

                write(buffer, offset, length);
            } catch (IOException e) {
                fail(e);
            } catch (RuntimeException e) {
                // A failure of the storage must not take the app down with
                // it. The recording is given up, and the app goes on.
                fail(new IOException("The recording could not be written: " + e.getMessage(), e));
            }
        }

        @Override
        public void onRecordingEnded() {
            if (state.hasEnded()) {
                return;
            }

            state.end();

            if (!targetIsMade && head.length() > 0) {
                // The recording was too short to tell what the stream
                // carries. The type that the player reports is used, so that
                // the recording is not lost.
                try {
                    makeTarget(AudioContainerSniffer.sniff(head.bytes(), 0, head.length()));
                    writeHead();
                } catch (IOException e) {
                    fail(e);
                    return;
                } catch (RuntimeException e) {
                    fail(new IOException("The recording could not be written: " + e.getMessage(), e));
                    return;
                }
            }

            RecordingStorage.closeQuietly(runningRecordingInfo.getTarget() == null
                    ? null : runningRecordingInfo.getTarget().stream);

            if (runningRecordingInfo.getTarget() != null) {
                // The name and the length of the recording go into the
                // collection of the media of the system, so that the apps of
                // the music show the recording with its name and its length.
                final String program = runningRecordingInfo.getProgramName();
                final String title = program.isEmpty()
                        ? runningRecordingInfo.getTitle() : program;
                RecordingStorage.describeTheEntry(context, runningRecordingInfo.getTarget(),
                        title,
                        Id3v2Tag.theArtistOf(runningRecordingInfo.getStationName()),
                        Id3v2Tag.THE_ALBUM,
                        runningRecordingInfo.getTiming().getTotalMillis());
                RecordingStorage.finalizeEntry(context, runningRecordingInfo.getTarget());
            }

            RecordingsManager.this.stopRecording(recordable);
        }

        /**
         * Writes the bytes that were held back.
         *
         * <p>A recording can begin in the middle of a frame. The file has to
         * begin at the beginning of a frame, so that a player reads it
         * without a noise at the start. The bytes in front of the first frame
         * are therefore left out.</p>
         */
        private void writeHead() throws IOException {
            int start = 0;
            final AudioContainer container = runningRecordingInfo.getContainer();

            if (container == AudioContainer.MP3 || container == AudioContainer.AAC) {
                final int frame = head.firstFrameStart();
                if (frame > 0) {
                    start = frame;
                }
            }

            // The bytes in front of the first frame are not in the file, and
            // the places of the songs of the stream have to be moved by that
            // many bytes to become the places of the songs of the file.
            runningRecordingInfo.setDroppedBytes(start);

            // The file can begin with a tag, and the audio can begin later
            // than the stream. Together they are the bytes that stand in
            // front of the audio.
            runningRecordingInfo.setBytesBeforeTheAudio(tagLength - start);

            write(head.bytes(), start, head.length() - start);
        }

        /**
         * Writes the rest of the piece that filled the head.
         */
        private void writeRest(byte[] buffer, int offset, int length, int taken)
                throws IOException {
            if (taken < length) {
                write(buffer, offset + taken, length - taken);
            }
        }

        /**
         * Makes the file of the recording.
         *
         * @param sniffed what the bytes of the stream say.
         */
        private void makeTarget(@NonNull AudioContainer sniffed) throws IOException {
            final AudioContainer container = resolveContainer(sniffed);

            if (!container.isKnown()) {
                throw new IOException("The format of the stream is not known, so the stream "
                        + "cannot be recorded without telling a lie about its content.");
            }

            final String fileName = runningRecordingInfo.getTitle() + "." + container.getExtension();
            final RecordingStorage.Target target =
                    RecordingStorage.create(context, fileName, container.getMimeType());

            runningRecordingInfo.setTarget(target);
            runningRecordingInfo.setFileName(fileName);
            runningRecordingInfo.setContainer(container);
            targetIsMade = true;

            // The tag that names the recording is written in front of the
            // audio. The audio itself is not touched, so that the recording
            // stays the broadcast of the station and nothing else.
            writeTheTagOfTheRecording();
        }

        /**
         * Writes the tag that names the recording.
         *
         * <p>Only the audio of MPEG carries a tag that the app can write
         * without changing the audio itself. The tag is written before the
         * audio, because a file in the collection of the media of the system
         * cannot be changed afterwards: the names of the songs of the
         * recording are in the cue sheet next to the file, because a station
         * says them while the recording runs.</p>
         */
        private void writeTheTagOfTheRecording() throws IOException {
            final AudioContainer container = runningRecordingInfo.getContainer();
            if (container != AudioContainer.MP3) {
                return;
            }
            final String program = runningRecordingInfo.getProgramName();
            final String title = program.isEmpty()
                    ? runningRecordingInfo.getTitle() : program;
            final Id3v2Tag tag = new Id3v2Tag(title,
                    Id3v2Tag.theArtistOf(runningRecordingInfo.getStationName()),
                    Id3v2Tag.THE_ALBUM,
                    "Recorded by RadioDroid");
            if (!tag.saysSomething()) {
                return;
            }
            final byte[] bytes = tag.toBytes();
            write(bytes, 0, bytes.length);
            tagLength = bytes.length;
        }

        /**
         * The container of the file.
         *
         * <p>The bytes of the stream have the last word. When they do not
         * tell, the type that the player reports is used, so that the file of
         * a stream that carries something unusual still has a name.</p>
         */
        @NonNull
        private AudioContainer resolveContainer(@NonNull AudioContainer sniffed) {
            if (sniffed.isKnown()) {
                return sniffed;
            }
            return AudioContainer.fromExtension(recordable.getExtension());
        }

        private void write(byte[] buffer, int offset, int length) throws IOException {
            final RecordingStorage.Target target = runningRecordingInfo.getTarget();
            if (target == null) {
                return;
            }
            target.stream.write(buffer, offset, length);
            runningRecordingInfo.setBytesWritten(runningRecordingInfo.getBytesWritten() + length);
            // The frames of the file are read while the file is written, so
            // that the time of every place of the file is known when the
            // recording ends. The bytes are the bytes of the file, so the
            // time of a place of the file is the time of that place in the
            // recording.
            runningRecordingInfo.getTiming().add(buffer, offset, length);
        }

        /**
         * The recording could not be written. The file that was begun is
         * thrown away, so that no broken file lies in the list.
         */
        private void fail(@NonNull IOException e) {
            AppLog.e(TAG, "The recording could not be written: " + e.getMessage(), e);

            state.fail();

            final RecordingStorage.Target target = runningRecordingInfo.getTarget();
            if (target != null) {
                RecordingStorage.discardEntry(context, target);
                runningRecordingInfo.setTarget(null);
            }

            runningRecordingInfo.setFailure(e.getMessage());
            showMessage(context.getString(R.string.error_recording_failed));

            recordable.stopRecording();
        }
    }

    private final Map<Recordable, RunningRecordingInfo> runningRecordings = new HashMap<>();
    private final ArrayList<DataRecording> savedRecordings = new ArrayList<>();

    public RecordingsManager(Context context) {
        this.context = context;
        publishInterruptedRecordings();
    }

    /**
     * Publishes the recordings that were cut short by the death of the app.
     *
     * <p>A recording that runs when the app dies keeps its entry marked as
     * pending, and the audio would be lost. The app publishes those entries
     * when it starts, so that the user keeps what was recorded.</p>
     */
    private void publishInterruptedRecordings() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return;
        }
        try {
            RecordingStorage.publishPendingEntries(context);
        } catch (Exception e) {
            AppLog.e(TAG, "The recordings that were cut short could not be published.", e);
        }
    }

    public void record(@NonNull Context context, @NonNull Recordable recordable) {
        if (!recordable.canRecord()) {
            return;
        }

        if (getRecordingInfo(recordable) == null) {
            if (!RecordingStorage.hasRecordingPermission(context)) {
                showMessage(context.getString(R.string.error_record_needs_write));
                return;
            }

            if (!RecordingStorage.hasFreeSpace(context)) {
                showMessage(context.getString(R.string.error_recording_no_space));
                return;
            }

            RunningRecordingInfo info = new RunningRecordingInfo();

            info.setRecordable(recordable);

            SharedPreferencesHolder prefs = new SharedPreferencesHolder(context);

            final String fileNameFormat = prefs.getString("record_name_formatting",
                    context.getString(R.string.settings_record_name_formatting_default));

            final Map<String, String> args = recordable.getRecordNameFormattingArgs();
            final Map<String, String> formattingArgs = (args != null) ? new HashMap<>(args) : new HashMap<>();

            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(System.currentTimeMillis());

            final Date currentTime = calendar.getTime();

            String dateStr = dateFormatter.format(currentTime);
            String timeStr = timeFormatter.format(currentTime);

            formattingArgs.put("date", dateStr);
            formattingArgs.put("time", timeStr);

            final int recordNum = prefs.getInt("record_num", 1);
            formattingArgs.put("index", Integer.toString(recordNum));

            final String recordTitle = buildRecordingTitle(recordable, fileNameFormat, formattingArgs, currentTime.getTime());

            info.setTitle(recordTitle);
            info.setStartTimeMillis(currentTime.getTime());
            info.setStationName(formattingArgs.get("station"));
            info.setProgramName(formattingArgs.get("program"));

            recordable.startRecording(new RunningRecordableListener(info, recordable));

            synchronized (runningRecordings) {
                runningRecordings.put(recordable, info);
            }

            prefs.putInt("record_num", recordNum + 1);
        }
    }

    /**
     * The preferences of the app.
     *
     * <p>A small holder keeps the calls of this class short.</p>
     */
    private static final class SharedPreferencesHolder {
        private final android.content.SharedPreferences preferences;

        SharedPreferencesHolder(@NonNull Context context) {
            this.preferences = PreferenceManager
                    .getDefaultSharedPreferences(context.getApplicationContext());
        }

        String getString(String key, String fallback) {
            try {
                return preferences.getString(key, fallback);
            } catch (ClassCastException e) {
                return fallback;
            }
        }

        int getInt(String key, int fallback) {
            try {
                return preferences.getInt(key, fallback);
            } catch (ClassCastException e) {
                return fallback;
            }
        }

        void putInt(String key, int value) {
            preferences.edit().putInt(key, value).apply();
        }
    }

    /**
     * The name of the recording file, without the file extension.
     *
     * <p>When the station reports the artist and the title of the track, the
     * name carries them, so that the recording of a song can be found again by
     * its name. The characters that a file name must not carry are removed and
     * the name stays inside the limit of the file system. When the station
     * does not report the track, the name format of the settings is used.</p>
     */
    private String buildRecordingTitle(@NonNull Recordable recordable,
                                       @NonNull String fileNameFormat,
                                       @NonNull Map<String, String> formattingArgs,
                                       long timestamp) {
        final StreamLiveInfo liveInfo = recordable.getRecordLiveInfo();

        // A recording of a schedule can carry the name that the user gave
        // to the programme. That name belongs in the name of the file, so
        // that the file of a show can be found again by the name of the
        // show. The format of the settings is not used for it, because the
        // format of the settings is the format of the user.
        final String program = formattingArgs.get("program");
        if (program != null && !program.trim().isEmpty()) {
            return RecordingFileNaming.buildNameOfAProgram(program,
                    (liveInfo != null) ? liveInfo.getArtist() : null,
                    (liveInfo != null) ? liveInfo.getTrack() : null,
                    timestamp);
        }

        if (liveInfo != null && liveInfo.hasArtistAndTrack()) {
            final String stationName = formattingArgs.get("station");

            return RecordingFileNaming.buildName(stationName, liveInfo.getArtist(),
                    liveInfo.getTrack(), timestamp);
        }

        return Utils.formatStringWithNamedArgs(fileNameFormat, formattingArgs);
    }

    public void stopRecording(@NonNull Recordable recordable) {
        recordable.stopRecording();

        RunningRecordingInfo info;
        synchronized (runningRecordings) {
            info = runningRecordings.remove(recordable);
        }

        // The entry of a recording that never began must not stay behind.
        if (info != null && info.getTarget() != null) {
            RecordingStorage.finalizeEntry(context, info.getTarget());
        }

        updateRecordingsList();
    }

    public RunningRecordingInfo getRecordingInfo(Recordable recordable) {
        synchronized (runningRecordings) {
            return runningRecordings.get(recordable);
        }
    }

    /**
     * The recordings that run at the moment.
     *
     * <p>The returned map is a copy, so that it can be read while another
     * recording is started or stopped.</p>
     */
    public Map<Recordable, RunningRecordingInfo> getRunningRecordings() {
        synchronized (runningRecordings) {
            return Collections.unmodifiableMap(new HashMap<>(runningRecordings));
        }
    }

    public List<DataRecording> getSavedRecordings() {
        synchronized (savedRecordings) {
            return new ArrayList<>(savedRecordings);
        }
    }

    public Observable getSavedRecordingsObservable() {
        return savedRecordingsObservable;
    }

    /**
     * Gives a saved recording another name.
     *
     * @param recording the recording.
     * @param newName   the new name, without the extension.
     * @return true when the recording was renamed.
     */
    public boolean renameRecording(@NonNull DataRecording recording, @NonNull String newName) {
        final String cleanName = Utils.sanitizeName(newName);
        if (cleanName.isEmpty() || recording.Name == null) {
            return false;
        }

        final String extension = extensionOf(recording.Name);
        final String newFileName = extension.isEmpty() ? cleanName : cleanName + "." + extension;

        try {
            if (recording.Uri != null) {
                final ContentValues values = new ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, newFileName);
                final int updated = context.getContentResolver()
                        .update(recording.Uri, values, null, null);
                if (updated <= 0) {
                    return false;
                }
            } else {
                final File file = fileOf(recording);
                if (file == null || !file.exists()) {
                    return false;
                }
                final File target = new File(file.getParentFile(), newFileName);
                if (!file.renameTo(target)) {
                    return false;
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "The recording could not be renamed.", e);
            return false;
        }

        recording.Name = newFileName;
        updateRecordingsList();
        return true;
    }

    /**
     * Throws a saved recording away.
     *
     * @param recording the recording.
     * @return true when the recording was thrown away.
     */
    public boolean deleteRecording(@NonNull DataRecording recording) {
        try {
            if (recording.Uri != null) {
                final int deleted = context.getContentResolver()
                        .delete(recording.Uri, null, null);
                if (deleted <= 0) {
                    return false;
                }
            } else {
                final File file = fileOf(recording);
                if (file == null || !file.exists() || !file.delete()) {
                    return false;
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "The recording could not be thrown away.", e);
            return false;
        }

        updateRecordingsList();
        return true;
    }

    /**
     * The extension of the name of a file.
     */
    @NonNull
    private static String extensionOf(@Nullable String fileName) {
        if (fileName == null) {
            return "";
        }
        final int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1);
    }

    /**
     * The file of a recording, when the app holds the file itself.
     */
    @Nullable
    private static File fileOf(@NonNull DataRecording recording) {
        if (recording.Name == null) {
            return null;
        }
        return new File(getRecordDir(), recording.Name);
    }

    public void updateRecordingsList() {
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "Updating recordings list");
        }

        final List<DataRecording> recordings = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Use MediaStore API for Android 10+
            updateRecordingsListFromMediaStore(recordings);
        } else {
            // Use legacy file system for older Android versions
            updateRecordingsListFromFiles(recordings);
        }

        Collections.sort(recordings, (o1, o2) -> Long.compare(
                o2.Time != null ? o2.Time.getTime() : 0L,
                o1.Time != null ? o1.Time.getTime() : 0L));

        synchronized (savedRecordings) {
            savedRecordings.clear();
            savedRecordings.addAll(recordings);
        }

        notifySavedRecordingsChanged();
    }

    /**
     * Tells the observers of the list that it has changed.
     *
     * <p>The observers update the views of the player, so they are called on
     * the thread of the user interface. The list is also read from the thread
     * that stops a recording. The rule that decides on which thread the
     * observers are called lives in {@link UiDelivery}, so that there is one
     * place for it in the app.</p>
     */
    private void notifySavedRecordingsChanged() {
        uiDelivery.deliver(savedRecordingsObservable::notifyObservers);
    }

    @androidx.annotation.RequiresApi(api = Build.VERSION_CODES.Q)
    private void updateRecordingsListFromMediaStore(List<DataRecording> recordings) {
        try {
            ContentResolver resolver = context.getContentResolver();

            String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.RELATIVE_PATH
            };

            // Only the files that are finished are shown. A recording that
            // failed leaves an entry that is still marked as pending, and
            // that entry is not a recording.
            //
            // Only the files that carry sound are shown as well. The list of
            // the songs of a recording lies next to the recording in the
            // folder, and it is a text file - it is not a recording.
            String selection = "(" + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?)"
                    + " AND (" + MediaStore.MediaColumns.IS_PENDING + " = 0"
                    + " OR " + MediaStore.MediaColumns.IS_PENDING + " IS NULL)"
                    + " AND (" + MediaStore.MediaColumns.MIME_TYPE + " LIKE 'audio/%'"
                    + " OR " + MediaStore.MediaColumns.MIME_TYPE + " LIKE 'video/%')";

            String sortOrder = MediaStore.MediaColumns.DATE_MODIFIED + " DESC";

            // The recordings are in the collection of the audio and in the
            // collection of the video: a recording of a transport stream has
            // the type "video/mp2t" and may not be put into the collection of
            // the audio.
            for (RecordingMediaKind kind : RecordingMediaKind.values()) {
                final Uri collection = RecordingStorage.collectionOf(kind);
                final String[] selectionArgs = {"%" + RecordingStorage.relativePathOf(kind) + "%"};

                try (android.database.Cursor cursor = resolver.query(
                        collection,
                        projection,
                        selection,
                        selectionArgs,
                        sortOrder)) {

                    if (cursor != null) {
                        final int idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                        final int nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                        final int dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);
                        final int sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                        final int mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE);

                        final java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();

                        while (cursor.moveToNext()) {
                            final String fileName = cursor.getString(nameColumn);
                            final long dateModified = cursor.getLong(dateColumn) * 1000;

                            DataRecording dr = new DataRecording();
                            dr.Name = fileName;
                            dr.Time = new Date(dateModified);
                            dr.Size = cursor.getLong(sizeColumn);
                            dr.MimeType = cursor.getString(mimeColumn);
                            dr.Uri = ContentUrisCompat.withAppendedId(
                                    collection, cursor.getLong(idColumn));
                            uris.add(dr.Uri);

                            recordings.add(dr);
                        }
                    }
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Error querying MediaStore for recordings", e);
            // Fallback to file system method
            updateRecordingsListFromFiles(recordings);
        }
    }

    private void updateRecordingsListFromFiles(List<DataRecording> recordings) {
        String path = getRecordDir();
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "Updating recordings from " + path);
        }

        File folder = new File(path);
        File[] files = folder.listFiles();
        if (files != null) {
            for (File f : files) {
                DataRecording dr = new DataRecording();
                dr.Name = f.getName();
                dr.Time = new Date(f.lastModified());
                dr.Size = f.length();
                dr.Uri = null;
                recordings.add(dr);
            }
        } else {
            AppLog.e(TAG, "Could not enumerate files in recordings directory");
        }
    }

    /**
     * Checks if the app has permission to record audio to storage.
     * @return true if recording is allowed, false otherwise
     */
    public boolean hasRecordingPermission() {
        return RecordingStorage.hasRecordingPermission(context);
    }

    /**
     * Gets the permissions needed for recording based on Android version.
     * @return array of permission strings needed
     */
    public String[] getRequiredPermissions() {
        return RecordingStorage.getRequiredPermissions();
    }

    /**
     * The folder of the recordings.
     */
    public static String getRecordDir() {
        return RecordingStorage.getRecordDirectory();
    }

    /**
     * Says something to the user.
     *
     * <p>The thread that stops a recording has no looper, so the message
     * goes to the thread of the user interface.</p>
     */
    private void showMessage(@NonNull final String message) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        } else {
            mainHandler.post(() -> Toast.makeText(context, message, Toast.LENGTH_LONG).show());
        }
    }

    /**
     * Makes the address of a file of the system.
     *
     * <p>The own class is used, because the class of the system is not there
     * on every device that the app runs on.</p>
     */
    private static final class ContentUrisCompat {
        static Uri withAppendedId(@NonNull Uri base, long id) {
            return android.content.ContentUris.withAppendedId(base, id);
        }
    }
}
