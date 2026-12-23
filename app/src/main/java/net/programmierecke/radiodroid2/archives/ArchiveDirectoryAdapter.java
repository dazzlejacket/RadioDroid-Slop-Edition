package net.programmierecke.radiodroid2.archives;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The rows of the stations and of the collections of the Internet Archive. */
public class ArchiveDirectoryAdapter extends RecyclerView.Adapter<ArchiveDirectoryAdapter.Holder> {

    /** What happens when a row is tapped. */
    public interface Listener {
        void onOpen(@NonNull ArchiveDirectory.Entry entry);
    }

    private final List<ArchiveDirectory.Entry> entries = new ArrayList<>();
    private final List<ArchiveDirectory.Entry> visible = new ArrayList<>();
    private final Listener listener;
    private String filter = "";

    public ArchiveDirectoryAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Replaces the rows. */
    public void submit(@NonNull List<ArchiveDirectory.Entry> rows) {
        entries.clear();
        entries.addAll(rows);
        applyFilter();
    }

    /**
     * Shows only the rows whose name or detail contain the text of the
     * user: the filter over the shows of a station, for example.
     */
    public void filter(@NonNull String query) {
        String previous = filter;
        filter = query.trim();
        if (!previous.equals(filter)) {
            applyFilter();
        }
    }

    private void applyFilter() {
        visible.clear();
        if (filter.isEmpty()) {
            visible.addAll(entries);
        } else {
            String needle = filter.toLowerCase(java.util.Locale.US);
            for (ArchiveDirectory.Entry entry : entries) {
                String text = (entry.name + "\n" + entry.detail)
                        .toLowerCase(java.util.Locale.US);
                if (text.contains(needle)) {
                    visible.add(entry);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_archive_entry, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        final ArchiveDirectory.Entry entry = visible.get(position);
        holder.title.setText(entry.name);
        holder.detail.setText(entry.detail);
        holder.icon.setText(entry.name.isEmpty() ? "" : entry.name.substring(0, 1).toUpperCase(Locale.US));
        holder.itemView.setOnClickListener(view -> listener.onOpen(entry));
    }

    @Override
    public int getItemCount() {
        return visible.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView detail;
        final TextView icon;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.textViewEntryTitle);
            detail = itemView.findViewById(R.id.textViewEntryDetail);
            icon = itemView.findViewById(R.id.textViewEntryIcon);
        }
    }
}
