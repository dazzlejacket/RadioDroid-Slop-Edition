package net.programmierecke.radiodroid2.recording;


import net.programmierecke.radiodroid2.ui.ActivityRecordingTimeline;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class RecordingsAdapter extends RecyclerView.Adapter<RecordingsAdapter.RecordingItemViewHolder> {
    final static String TAG = "RecordingsAdapter";

    /** How often the progress of a running recording is refreshed. */
    private static final long PROGRESS_UPDATE_INTERVAL_MS = 1000L;

    class RecordingItemViewHolder extends RecyclerView.ViewHolder {
        final ViewGroup viewRoot;
        final TextView textViewTitle;
        final TextView textViewTime;
        final View buttonMore;

        private RecordingItemViewHolder(View itemView) {
            super(itemView);

            viewRoot = (ViewGroup) itemView;
            textViewTitle = itemView.findViewById(R.id.textViewTitle);
            textViewTime = itemView.findViewById(R.id.textViewTime);
            buttonMore = itemView.findViewById(R.id.buttonRecordingMore);
        }
    }

    private final Context context;
    private final RecordingsManager recordingsManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DateFormat dateFormatter = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    /**
     * The shortest part of the stream that is worth saving.
     *
     * <p>Below this length the buffer holds no whole part of the stream, and
     * a clip of it would be an empty file.</p>
     */
    private static final long MINIMUM_CLIP_MILLIS = 10_000L;

    private List<DataRecording> recordings;
    private RecyclerView recyclerView;

    // The views of the panel that shows the running recording. They are part
    // of the page of the recordings, so they are found through the list.
    private View layoutRecordingProgress;
    private TextView textViewRecordingProgressName;
    private TextView textViewRecordingProgressTime;
    private TextView textViewRecordingProgressSize;

    // The views of the panel of the time shift. They are part of the page of
    // the recordings as well.
    private View layoutTimeshift;
    private TextView textViewTimeshiftBuffered;
    private Button buttonSaveClip;

    private boolean progressUpdatesRunning;

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            updateRunningRecording();

            if (progressUpdatesRunning) {
                handler.postDelayed(this, PROGRESS_UPDATE_INTERVAL_MS);
            }
        }
    };

    public RecordingsAdapter(@NonNull Context context) {
        this.context = context;
        this.recordingsManager = getRecordingsManager(context);
    }

    private static @Nullable
    RecordingsManager getRecordingsManager(@NonNull Context context) {
        final Context appContext = context.getApplicationContext();

        if (appContext instanceof RadioDroidApp) {
            return ((RadioDroidApp) appContext).getRecordingsManager();
        }

        return null;
    }

    @NonNull
    @Override
    public RecordingsAdapter.RecordingItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        View itemView = inflater.inflate(R.layout.list_item_recording, parent, false);
        return new RecordingItemViewHolder(itemView);
    }

    @Override
    public void onBindViewHolder(@NonNull RecordingItemViewHolder holder, int position) {
        final DataRecording recording = recordings.get(position);

        holder.textViewTitle.setText(recording.Name);
        holder.textViewTime.setText(getRecordingTime(recording));

        holder.viewRoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openRecording(recording);
            }
        });

        if (holder.buttonMore != null) {
            holder.buttonMore.setOnClickListener(view -> showActions(view, recording));
        }

        holder.viewRoot.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showActions(view, recording);
                return true;
            }
        });
    }

    /**
     * Shows what can be done with a saved recording.
     */
    private void showActions(@NonNull View view, @NonNull DataRecording recording) {
        final PopupMenu menu = new PopupMenu(context, view);
        menu.getMenuInflater().inflate(R.menu.menu_recording_item, menu.getMenu());

        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                final int id = item.getItemId();

                if (id == R.id.action_recording_play) {
                    final Uri uri = uriOf(recording);
                    if (uri != null) {
                        openTheRecordingInAnotherApp(recording, uri);
                    }
                    return true;
                }
                if (id == R.id.action_recording_rename) {
                    askForNewName(recording);
                    return true;
                }
                if (id == R.id.action_recording_share) {
                    shareRecording(recording);
                    return true;
                }
                if (id == R.id.action_recording_delete) {
                    askToDelete(recording);
                    return true;
                }

                return false;
            }
        });

        menu.show();
    }

    /**
     * Asks the user for the new name of a recording.
     */
    private void askForNewName(@NonNull final DataRecording recording) {
        if (recordingsManager == null) {
            return;
        }

        final EditText input = new EditText(context);
        input.setText(recording.Name);
        input.setSelection(input.getText().length());

        new AlertDialog.Builder(context)
                .setTitle(R.string.recording_action_rename)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final String newName = input.getText().toString();
                        if (recordingsManager.renameRecording(recording, newName)) {
                            Toast.makeText(context, R.string.recording_renamed, Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(context, R.string.recording_rename_failed, Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .show();
    }

    /**
     * Asks the user whether a recording may be thrown away.
     */
    private void askToDelete(@NonNull final DataRecording recording) {
        if (recordingsManager == null) {
            return;
        }

        new AlertDialog.Builder(context)
                .setMessage(context.getString(R.string.recording_delete_question, recording.Name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (recordingsManager.deleteRecording(recording)) {
                            Toast.makeText(context, R.string.recording_deleted, Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(context, R.string.recording_delete_failed, Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .show();
    }

    /**
     * Gives a recording to another app.
     */
    private void shareRecording(@NonNull DataRecording recording) {
        final Uri uri = uriOf(recording);
        if (uri == null) {
            Toast.makeText(context, R.string.recording_no_app_to_share, Toast.LENGTH_LONG).show();
            return;
        }

        final Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(recording.MimeType != null ? recording.MimeType : "audio/*");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            context.startActivity(Intent.createChooser(intent, null));
        } catch (Exception e) {
            AppLog.e(TAG, "The recording could not be shared: " + e.getMessage());
            Toast.makeText(context, R.string.recording_no_app_to_share, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * The place of a recording, so that another app can read it.
     *
     * <p>On Android 10 and later the system holds the file, and the address
     * of the system is used. On the older systems the app holds the file, and
     * the file is given to the other app with the help of the provider of the
     * app.</p>
     */
    @Nullable
    private Uri uriOf(@NonNull DataRecording recording) {
        if (recording.Uri != null) {
            return recording.Uri;
        }

        final File file = new File(RecordingsManager.getRecordDir(), recording.Name);
        if (!file.exists()) {
            return null;
        }

        try {
            return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
        } catch (Exception e) {
            AppLog.e(TAG, "The address of the recording could not be made: " + e.getMessage());
            return null;
        }
    }

    /**
     * The time when the recording was made.
     */
    private String getRecordingTime(@NonNull DataRecording recording) {
        final Date time = recording.Time;

        if (time == null) {
            return "";
        }

        return context.getString(R.string.recording_saved_at, dateFormatter.format(time));
    }

    public void setRecordings(List<DataRecording> recordings) {
        // The running recording is checked before the list, because the panel
        // of the running recording is not part of the list.
        updateRunningRecording();

        if (this.recordings != null && recordings.size() == this.recordings.size()) {
            boolean same = true;
            for (int i = 0; i < recordings.size(); i++) {
                if (!recordings.get(i).equals(this.recordings.get(i))) {
                    same = false;
                    break;
                }
            }

            if (same) {
                return;
            }
        }

        this.recordings = recordings;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return recordings != null ? recordings.size() : 0;
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);

        this.recyclerView = recyclerView;

        // The timer is stopped when the list leaves the window, so that it
        // does not run when the player is closed.
        recyclerView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View view) {
                startProgressUpdates();
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View view) {
                stopProgressUpdates();
            }
        });

        startProgressUpdates();
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        stopProgressUpdates();

        this.recyclerView = null;

        super.onDetachedFromRecyclerView(recyclerView);
    }

    /**
     * Starts the timer that refreshes the progress of the running recording.
     */
    private void startProgressUpdates() {
        if (progressUpdatesRunning) {
            return;
        }

        progressUpdatesRunning = true;

        handler.removeCallbacks(progressUpdater);
        handler.post(progressUpdater);
    }

    /**
     * Stops the timer that refreshes the progress of the running recording.
     */
    private void stopProgressUpdates() {
        progressUpdatesRunning = false;

        handler.removeCallbacks(progressUpdater);
    }

    /**
     * Shows the progress of the running recording, or hides it when no
     * recording runs.
     *
     * <p>The timer keeps running while the page is open, also when no
     * recording runs. The time shift buffer grows all the time, so its label
     * would stand still otherwise.</p>
     */
    private void updateRunningRecording() {
        final RunningRecordingInfo info = getRunningRecordingInfo();

        updateTimeshift();

        if (info == null) {
            hideRecordingProgress();
            return;
        }

        showRecordingProgress(info);
        startProgressUpdates();
    }

    /**
     * Shows how much of the stream the buffer of the time shift holds.
     */
    private void updateTimeshift() {
        if (!resolveTimeshiftViews()) {
            return;
        }

        final TimeshiftManager timeshift = getTimeshiftManager(context);

        if (timeshift == null || !timeshift.isEnabled()) {
            layoutTimeshift.setVisibility(View.GONE);
            return;
        }

        layoutTimeshift.setVisibility(View.VISIBLE);

        final long buffered = timeshift.getBufferedMillis();
        if (buffered <= 0L) {
            textViewTimeshiftBuffered.setText(R.string.timeshift_buffer_empty);
        } else {
            textViewTimeshiftBuffered.setText(context.getString(R.string.timeshift_buffered,
                    RecordingProgress.formatDuration(buffered)));
        }
    }

    /**
     * The buffer of the time shift of the app.
     */
    private static @Nullable
    TimeshiftManager getTimeshiftManager(@NonNull Context context) {
        final Context appContext = context.getApplicationContext();

        if (appContext instanceof RadioDroidApp) {
            return ((RadioDroidApp) appContext).getTimeshiftManager();
        }

        return null;
    }

    /**
     * Finds the views of the panel of the time shift.
     */
    private boolean resolveTimeshiftViews() {
        if (layoutTimeshift != null) {
            return true;
        }

        if (recyclerView == null) {
            return false;
        }

        final View parent = recyclerView.getParent() instanceof View
                ? (View) recyclerView.getParent() : null;

        if (parent == null) {
            return false;
        }

        final View panel = parent.findViewById(R.id.layoutTimeshift);
        final TextView buffered = panel == null ? null
                : panel.findViewById(R.id.textViewTimeshiftBuffered);
        final Button save = panel == null ? null : panel.findViewById(R.id.buttonSaveClip);

        if (panel == null || buffered == null || save == null) {
            return false;
        }

        layoutTimeshift = panel;
        textViewTimeshiftBuffered = buffered;
        buttonSaveClip = save;

        buttonSaveClip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showClipChoices(view);
            }
        });

        return true;
    }

    /**
     * Shows how long a part of the stream may be.
     *
     * <p>Only the lengths that the buffer really holds are offered, so that
     * the user cannot ask for more than there is.</p>
     */
    private void showClipChoices(@NonNull View view) {
        final TimeshiftManager timeshift = getTimeshiftManager(context);
        if (timeshift == null || !timeshift.isEnabled()) {
            Toast.makeText(context, R.string.timeshift_disabled, Toast.LENGTH_LONG).show();
            return;
        }

        final long buffered = timeshift.getBufferedMillis();

        final int[] lengths = {5, 10, 15};
        final java.util.List<String> titles = new java.util.ArrayList<>();
        final java.util.List<Long> allowed = new java.util.ArrayList<>();

        for (int length : lengths) {
            final long millis = length * 60_000L;
            if (buffered >= millis) {
                titles.add(context.getString(R.string.timeshift_save_last,
                        RecordingProgress.formatDuration(millis)));
                allowed.add(millis);
            }
        }

        if (titles.isEmpty()) {
            // The buffer holds less than the shortest length that is offered.
            // The user may still keep what the buffer really holds, so that
            // the button is never dead while the stream plays.
            if (buffered < MINIMUM_CLIP_MILLIS) {
                Toast.makeText(context, R.string.timeshift_nothing_to_save, Toast.LENGTH_LONG).show();
                return;
            }
            titles.add(context.getString(R.string.timeshift_save_all,
                    RecordingProgress.formatDuration(buffered)));
            allowed.add(buffered);
        }

        final PopupMenu menu = new PopupMenu(context, view);
        final android.view.Menu menuView = menu.getMenu();

        for (int i = 0; i < titles.size(); i++) {
            menuView.add(0, i, i, titles.get(i));
        }

        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                final int index = item.getItemId();
                if (index < 0 || index >= allowed.size()) {
                    return false;
                }
                saveClip(allowed.get(index));
                return true;
            }
        });

        menu.show();
    }

    /**
     * Saves a part of the stream as a file.
     *
     * <p>The bytes are copied on a thread of its own, so that the player
     * keeps playing while the file is written.</p>
     */
    private void saveClip(final long durationMillis) {
        final TimeshiftManager timeshift = getTimeshiftManager(context);
        if (timeshift == null) {
            return;
        }

        final String stationName = currentStationName();

        Toast.makeText(context, R.string.timeshift_saving, Toast.LENGTH_SHORT).show();

        final Thread worker = new Thread(() -> {
            String message = null;
            boolean saved = false;

            try {
                final TimeshiftManager.TimeshiftClip clip =
                        timeshift.saveClip(durationMillis, stationName);
                if (clip == null) {
                    message = context.getString(R.string.timeshift_nothing_to_save);
                } else {
                    saved = true;
                    message = context.getString(R.string.timeshift_saved, clip.fileName);
                }
            } catch (IOException e) {
                AppLog.e(TAG, "The part of the stream could not be saved: " + e.getMessage());
                message = context.getString(R.string.timeshift_save_failed);
            }

            final String text = message;
            final boolean ok = saved;

            handler.post(() -> {
                Toast.makeText(context, text, Toast.LENGTH_LONG).show();
                if (ok && recordingsManager != null) {
                    recordingsManager.updateRecordingsList();
                }
            });
        });

        worker.start();
    }

    /**
     * The name of the station that is played.
     */
    @NonNull
    private String currentStationName() {
        final DataRadioStation station = Utils.getCurrentOrLastStation(context);
        if (station == null || station.Name == null || station.Name.isEmpty()) {
            return "Radio";
        }
        return station.Name;
    }

    /**
     * The recording that runs at the moment, if there is one.
     */
    private @Nullable
    RunningRecordingInfo getRunningRecordingInfo() {
        if (recordingsManager == null) {
            return null;
        }

        final Map<Recordable, RunningRecordingInfo> runningRecordings = recordingsManager.getRunningRecordings();

        if (runningRecordings.isEmpty()) {
            return null;
        }

        return runningRecordings.values().iterator().next();
    }

    /**
     * Shows the name of the file that is written, how long the recording runs
     * and how many bytes were written.
     */
    private void showRecordingProgress(@NonNull RunningRecordingInfo info) {
        if (!resolveRecordingProgressViews()) {
            return;
        }

        layoutRecordingProgress.setVisibility(View.VISIBLE);

        textViewRecordingProgressName.setText(info.getFileName());
        textViewRecordingProgressTime.setText(context.getString(R.string.recording_running_time,
                RecordingProgress.formatDuration(info.getElapsedMillis())));
        textViewRecordingProgressSize.setText(context.getString(R.string.recording_running_size,
                Utils.getReadableBytes(info.getBytesWritten())));
    }

    private void hideRecordingProgress() {
        if (layoutRecordingProgress != null) {
            layoutRecordingProgress.setVisibility(View.GONE);
        }
    }

    /**
     * Finds the views of the panel of the running recording, which are part of
     * the page of the recordings.
     */
    private boolean resolveRecordingProgressViews() {
        if (layoutRecordingProgress != null) {
            return true;
        }

        if (recyclerView == null) {
            return false;
        }

        final View parent = recyclerView.getParent() instanceof View
                ? (View) recyclerView.getParent() : null;

        if (parent == null) {
            return false;
        }

        final View panel = parent.findViewById(R.id.layoutRecordingProgress);

        if (panel == null) {
            return false;
        }

        final TextView name = panel.findViewById(R.id.textViewRecordingProgressName);
        final TextView time = panel.findViewById(R.id.textViewRecordingProgressTime);
        final TextView size = panel.findViewById(R.id.textViewRecordingProgressSize);

        if (name == null || time == null || size == null) {
            return false;
        }

        layoutRecordingProgress = panel;
        textViewRecordingProgressName = name;
        textViewRecordingProgressTime = time;
        textViewRecordingProgressSize = size;

        return true;
    }

    void openRecording(DataRecording theData) {
        final Uri uri = uriOf(theData);
        if (uri == null) {
            Toast.makeText(context, R.string.recording_no_app_found, Toast.LENGTH_LONG).show();
            return;
        }

        // The screen of the app shows the songs of the recording and plays
        // it, so that the user can go to a song without leaving the app.
        try {
            context.startActivity(ActivityRecordingTimeline.theIntent(context, uri,
                    theData.Name, theData.MimeType));
        } catch (Exception failure) {
            AppLog.w(TAG, "The screen of the songs could not be opened: "
                    + failure.getMessage());
            openTheRecordingInAnotherApp(theData, uri);
        }
    }

    /**
     * Opens the recording in another app of the device.
     */
    private void openTheRecordingInAnotherApp(@NonNull DataRecording theData, @NonNull Uri uri) {
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "play: " + uri);
        }

        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, theData.MimeType != null ? theData.MimeType : "audio/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        try {
            context.startActivity(i);
        } catch (Exception e) {
            AppLog.e(TAG, "The recording could not be played: " + e.getMessage());
            Toast.makeText(context, R.string.recording_no_app_found, Toast.LENGTH_LONG).show();
        }
    }
}
