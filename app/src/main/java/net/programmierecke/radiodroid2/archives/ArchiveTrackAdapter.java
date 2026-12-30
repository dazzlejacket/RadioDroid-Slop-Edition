package net.programmierecke.radiodroid2.archives;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;

import java.util.ArrayList;
import java.util.List;

/** The rows of the playlist of a historical broadcast. */
public class ArchiveTrackAdapter extends RecyclerView.Adapter<ArchiveTrackAdapter.Holder> {

    /** What happens when a row with a timestamp is tapped. */
    public interface Listener {
        void onSeek(@NonNull ArchiveTrack track);
    }

    private final List<ArchiveTrack> tracks = new ArrayList<>();
    private final Listener listener;
    @Nullable
    private ArchiveTrack active;

    public ArchiveTrackAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Replaces the rows. */
    public void submit(@NonNull List<ArchiveTrack> rows) {
        tracks.clear();
        tracks.addAll(rows);
        notifyDataSetChanged();
    }

    /** Marks the song that is heard now. */
    public void setActive(@Nullable ArchiveTrack track) {
        active = track;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_archive_track, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        final ArchiveTrack track = tracks.get(position);
        holder.title.setText(track.title.isEmpty() ? track.artist : track.title);
        StringBuilder caption = new StringBuilder(track.title.isEmpty() ? "" : track.artist);
        if (track.album != null && !track.album.isEmpty()) {
            if (caption.length() > 0) {
                caption.append(" · ");
            }
            caption.append(track.album);
        }
        if (track.year != null && !track.year.isEmpty()) {
            if (caption.length() > 0) {
                caption.append(" · ");
            }
            caption.append(track.year);
        }
        holder.artist.setText(caption.toString());
        if (track.hasOffset()) {
            holder.offset.setVisibility(View.VISIBLE);
            holder.offset.setText(ArchiveTracklist.formatTheTime(track.offsetSeconds * 1000L));
            holder.play.setVisibility(View.VISIBLE);
            holder.itemView.setClickable(true);
            holder.itemView.setOnClickListener(view -> listener.onSeek(track));
        } else if (track.hasAudioUrl()) {
            holder.offset.setVisibility(View.VISIBLE);
            holder.offset.setText(track.durationSeconds > 0L
                    ? ArchiveTracklist.formatTheTime(track.durationSeconds * 1000L)
                    : "#" + (position + 1));
            holder.play.setVisibility(View.VISIBLE);
            holder.itemView.setClickable(true);
            holder.itemView.setOnClickListener(view -> listener.onSeek(track));
        } else {
            holder.offset.setVisibility(View.GONE);
            holder.play.setVisibility(View.GONE);
            holder.itemView.setClickable(false);
            holder.itemView.setOnClickListener(null);
        }
        boolean isActive = track == active;
        holder.itemView.setActivated(isActive);
        holder.itemView.setAlpha(isActive ? 1f : 0.85f);
    }

    @Override
    public int getItemCount() {
        return tracks.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView offset;
        final TextView title;
        final TextView artist;
        final ImageView play;

        Holder(@NonNull View itemView) {
            super(itemView);
            offset = itemView.findViewById(R.id.textViewTrackOffset);
            title = itemView.findViewById(R.id.textViewTrackTitle);
            artist = itemView.findViewById(R.id.textViewTrackArtist);
            play = itemView.findViewById(R.id.imageTrackPlay);
        }
    }
}
