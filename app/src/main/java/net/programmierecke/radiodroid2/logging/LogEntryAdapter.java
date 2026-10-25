package net.programmierecke.radiodroid2.logging;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Shows the lines of the log.
 *
 * <p>The newest line is at the top, so the thing that just happened can be
 * read without scrolling.</p>
 */
public class LogEntryAdapter extends ListAdapter<LogEntry, LogEntryAdapter.LogViewHolder> {

    private static final int COLOR_VERBOSE = Color.parseColor("#8a8a8a");
    private static final int COLOR_DEBUG = Color.parseColor("#00897b");
    private static final int COLOR_INFO = Color.parseColor("#1d6293");
    private static final int COLOR_WARN = Color.parseColor("#e07b00");
    private static final int COLOR_ERROR = Color.parseColor("#d32f2f");

    private static final DiffUtil.ItemCallback<LogEntry> DIFF = new DiffUtil.ItemCallback<LogEntry>() {
        @Override
        public boolean areItemsTheSame(@NonNull LogEntry oldItem, @NonNull LogEntry newItem) {
            return oldItem.getTimestampMs() == newItem.getTimestampMs()
                    && oldItem.getTag().equals(newItem.getTag());
        }

        @Override
        public boolean areContentsTheSame(@NonNull LogEntry oldItem, @NonNull LogEntry newItem) {
            return oldItem.getLevel().equals(newItem.getLevel())
                    && oldItem.getMessage().equals(newItem.getMessage());
        }
    };

    public LogEntryAdapter() {
        super(DIFF);
    }

    /**
     * Shows the given lines. The newest line has to be the last one of the
     * list, it ends up at the top.
     *
     * @param newEntries the lines to show
     */
    public void setEntries(List<LogEntry> newEntries) {
        List<LogEntry> lines = newEntries == null
                ? Collections.emptyList()
                : new ArrayList<>(newEntries);
        Collections.reverse(lines);
        submitList(lines);
    }

    @NonNull
    @Override
    public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item_log, parent, false);
        return new LogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
        LogEntry entry = getItem(position);
        holder.textView.setText(entry.format());
        holder.textView.setTextColor(getColor(entry.getLevel()));
    }

    private int getColor(LogLevel level) {
        if (level == null) {
            return COLOR_INFO;
        }
        switch (level) {
            case VERBOSE:
                return COLOR_VERBOSE;
            case DEBUG:
                return COLOR_DEBUG;
            case WARN:
                return COLOR_WARN;
            case ERROR:
                return COLOR_ERROR;
            case INFO:
            default:
                return COLOR_INFO;
        }
    }

    static class LogViewHolder extends RecyclerView.ViewHolder {
        final TextView textView;

        LogViewHolder(@NonNull View itemView) {
            super(itemView);
            textView = itemView.findViewById(R.id.textViewLogLine);
        }
    }
}
