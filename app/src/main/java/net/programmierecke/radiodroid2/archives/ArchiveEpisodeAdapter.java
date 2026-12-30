package net.programmierecke.radiodroid2.archives;

import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The rows of the broadcasts of a browse: one broadcast, one row. */
public class ArchiveEpisodeAdapter extends RecyclerView.Adapter<ArchiveEpisodeAdapter.Holder> {

    /** What happens when a row is tapped. */
    public interface Listener {
        void onOpen(@NonNull ArchiveEpisode episode);
    }

    private final List<ArchiveEpisode> episodes = new ArrayList<>();
    private final List<ArchiveEpisode> visible = new ArrayList<>();
    private final Listener listener;
    private String filter = "";

    public ArchiveEpisodeAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Adds the next page of a browse at the end. */
    public void add(@NonNull List<ArchiveEpisode> rows) {
        episodes.addAll(rows);
        applyFilter();
    }

    /** Replaces the rows. */
    public void submit(@NonNull List<ArchiveEpisode> rows) {
        episodes.clear();
        episodes.addAll(rows);
        applyFilter();
    }

    /**
     * Shows only the rows whose show, host, station or date contain the
     * text of the user — the filter of a section of the archives, so that a
     * list of hundreds of broadcasts can be walked with one word.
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
            visible.addAll(episodes);
        } else {
            String needle = filter.toLowerCase(java.util.Locale.US);
            for (ArchiveEpisode episode : episodes) {
                if (theSearchText(episode).contains(needle)) {
                    visible.add(episode);
                }
            }
        }
        notifyDataSetChanged();
    }

    /** Everything of a broadcast that the filter of the section looks at. */
    @NonNull
    private static String theSearchText(@NonNull ArchiveEpisode episode) {
        StringBuilder text = new StringBuilder();
        text.append(episode.showTitle).append('\n');
        if (episode.dj != null) {
            text.append(episode.dj).append('\n');
        }
        text.append(episode.station);
        if (episode.broadcastDateMs > 0L) {
            java.util.Calendar calendar = java.util.Calendar.getInstance(
                    java.util.TimeZone.getTimeZone("UTC"), java.util.Locale.US);
            calendar.clear();
            calendar.setTimeInMillis(episode.broadcastDateMs);
            text.append('\n').append(String.format(java.util.Locale.US, "%1$tB %1$te, %1$tY",
                    calendar.getTimeInMillis()))
                    .append('\n').append(String.format(java.util.Locale.US, "%1$tY", calendar.getTimeInMillis()));
        }
        return text.toString().toLowerCase(java.util.Locale.US);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_archive_episode, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        final ArchiveEpisode episode = visible.get(position);
        holder.title.setText(episode.showTitle);
        holder.detail.setText(theDetail(holder, episode));
        ImageLoader.loadImage(holder.itemView.getContext(), episode.artworkUrl, holder.artwork);
        if (episode.liveInProgress) {
            holder.itemView.setOnClickListener(null);
            holder.itemView.setClickable(false);
            holder.itemView.setAlpha(0.72f);
            holder.play.setVisibility(View.GONE);
        } else {
            holder.itemView.setAlpha(1f);
            holder.itemView.setClickable(true);
            holder.itemView.setOnClickListener(view -> listener.onOpen(episode));
            holder.play.setVisibility(View.VISIBLE);
        }
    }

    /** The second line of a row: the host and the date of the broadcast. */
    @NonNull
    private static String theDetail(@NonNull Holder holder, @NonNull ArchiveEpisode episode) {
        StringBuilder detail = new StringBuilder();
        if (episode.liveInProgress) {
            detail.append(holder.itemView.getContext().getString(R.string.archives_on_air_now));
        }
        if (episode.dj != null && !episode.dj.isEmpty()) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(episode.dj);
        }
        if (episode.broadcastDateMs > 0L) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(DateFormat.getMediumDateFormat(holder.itemView.getContext())
                    .format(new Date(episode.broadcastDateMs)));
        }
        if (episode.durationSeconds > 0L) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(ArchiveDurationFormat.mediaLabel(episode.durationSeconds));
        }
        if (detail.length() == 0) {
            detail.append(episode.station);
        }
        return detail.toString();
    }

    @Override
    public int getItemCount() {
        return visible.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView artwork;
        final ImageView play;
        final TextView title;
        final TextView detail;

        Holder(@NonNull View itemView) {
            super(itemView);
            artwork = itemView.findViewById(R.id.imageEpisodeArtwork);
            play = itemView.findViewById(R.id.imageEpisodePlay);
            title = itemView.findViewById(R.id.textViewEpisodeTitle);
            detail = itemView.findViewById(R.id.textViewEpisodeDetail);
        }
    }
}
