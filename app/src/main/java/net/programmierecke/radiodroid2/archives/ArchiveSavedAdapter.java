package net.programmierecke.radiodroid2.archives;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

/** The rows of the broadcasts that the app remembers. */
public class ArchiveSavedAdapter extends RecyclerView.Adapter<ArchiveSavedAdapter.Holder> {

    /** What happens when a row is tapped. */
    public interface Listener {
        void onOpen(@NonNull ArchiveShow show);
    }

    private final List<ArchiveShow> shows = new ArrayList<>();
    private final Listener listener;

    public ArchiveSavedAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Replaces the rows. */
    public void submit(@NonNull List<ArchiveShow> rows) {
        shows.clear();
        shows.addAll(rows);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_archive_saved, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        final ArchiveShow show = shows.get(position);
        holder.title.setText(show.showTitle);
        holder.station.setText(show.station);
        ImageLoader.loadImage(holder.itemView.getContext(), show.artworkUrl, holder.artwork);
        if (show.hasProgress() && show.durationSeconds > 0L) {
            int percent = (int) Math.min(100L, 100L * show.lastPositionMs
                    / Math.max(1L, show.durationSeconds * 1000L));
            holder.progress.setVisibility(View.VISIBLE);
            holder.progress.setProgress(percent);
        } else {
            holder.progress.setVisibility(show.hasProgress() ? View.VISIBLE : View.GONE);
            holder.progress.setProgress(show.hasProgress() ? 40 : 0);
        }
        holder.itemView.setOnClickListener(view -> listener.onOpen(show));
    }

    @Override
    public int getItemCount() {
        return shows.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView artwork;
        final TextView title;
        final TextView station;
        final ProgressBar progress;

        Holder(@NonNull View itemView) {
            super(itemView);
            artwork = itemView.findViewById(R.id.imageSavedArtwork);
            title = itemView.findViewById(R.id.textViewSavedTitle);
            station = itemView.findViewById(R.id.textViewSavedStation);
            progress = itemView.findViewById(R.id.progressSaved);
        }
    }
}
