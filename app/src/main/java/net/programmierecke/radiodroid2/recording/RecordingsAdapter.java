package net.programmierecke.radiodroid2.recording;

import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;

import java.io.File;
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

        private RecordingItemViewHolder(View itemView) {
            super(itemView);

            viewRoot = (ViewGroup) itemView;
            textViewTitle = itemView.findViewById(R.id.textViewTitle);
            textViewTime = itemView.findViewById(R.id.textViewTime);
        }
    }

    private final Context context;
    private final RecordingsManager recordingsManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DateFormat dateFormatter = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    private List<DataRecording> recordings;
    private RecyclerView recyclerView;

    // The views of the panel that shows the running recording. They are part
    // of the page of the recordings, so they are found through the list.
    private View layoutRecordingProgress;
    private TextView textViewRecordingProgressName;
    private TextView textViewRecordingProgressTime;
    private TextView textViewRecordingProgressSize;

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
     */
    private void updateRunningRecording() {
        final RunningRecordingInfo info = getRunningRecordingInfo();

        if (info == null) {
            hideRecordingProgress();
            stopProgressUpdates();
            return;
        }

        showRecordingProgress(info);
        startProgressUpdates();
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
        ProgressDialog dialog = ProgressDialog.show(context, "Loading...", "Please wait...", true, false);
        String path = RecordingsManager.getRecordDir() + "/" + theData.Name;
        if (BuildConfig.DEBUG) {
            AppLog.d(TAG, "play: " + path);
        }

        Intent i = new Intent(path);
        i.setAction(android.content.Intent.ACTION_VIEW);

        File file = new File(path);
        Uri fileUri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
        i.setDataAndType(fileUri, "audio/*");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            ClipData clip = ClipData.newUri(context.getContentResolver(), "Record", fileUri);
            i.setClipData(clip);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            List<ResolveInfo> resInfoList =
                    context.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY);

            for (ResolveInfo resolveInfo : resInfoList) {
                String packageName = resolveInfo.activityInfo.packageName;
                context.grantUriPermission(packageName, fileUri,
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                dialog.dismiss();
            }
        }

        context.startActivity(i);
        dialog.dismiss();
    }
}
