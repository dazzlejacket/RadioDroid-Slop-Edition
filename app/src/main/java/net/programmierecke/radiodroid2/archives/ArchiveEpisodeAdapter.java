package net.programmierecke.radiodroid2.archives;

import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    @NonNull
    private Map<String, ArchiveShow> progressMap = Collections.emptyMap();
    @Nullable
    private String activeSavedId;
    private boolean activeIsPlaying;

    public ArchiveEpisodeAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Updates saved listening progress and the currently active broadcast for status badges. */
    public void setProgressMap(@NonNull Map<String, ArchiveShow> map,
                               @Nullable String activeSavedId,
                               boolean activeIsPlaying) {
        this.progressMap = map;
        this.activeSavedId = activeSavedId;
        this.activeIsPlaying = activeIsPlaying;
        notifyDataSetChanged();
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
        final ArchiveShow saved = progressMap.get(episode.savedId());
        final boolean isActive = activeSavedId != null && activeSavedId.equals(episode.savedId());
        final boolean playable = episode.hasPlayableAudio();

        holder.title.setText(episode.showTitle);
        holder.detail.setText(theDetail(holder, episode, saved, isActive, activeIsPlaying));
        ImageLoader.loadImage(holder.itemView.getContext(), episode.artworkUrl, holder.artwork);

        if (saved != null && (saved.played || saved.lastPositionMs > 0L)) {
            holder.progress.setVisibility(View.VISIBLE);
            if (saved.played) {
                holder.progress.setProgress(1000);
            } else if (saved.durationSeconds > 0L) {
                int permille = (int) Math.min(1000L, Math.max(20L,
                        (saved.lastPositionMs) / Math.max(1L, saved.durationSeconds)));
                holder.progress.setProgress(permille);
            } else {
                holder.progress.setProgress(150);
            }
        } else {
            holder.progress.setVisibility(View.GONE);
        }

        if (episode.liveInProgress || !playable) {
            holder.itemView.setOnClickListener(null);
            holder.itemView.setClickable(false);
            holder.itemView.setAlpha(0.68f);
            holder.play.setVisibility(View.GONE);
        } else {
            holder.itemView.setAlpha(saved != null && saved.played && !isActive ? 0.80f : 1f);
            holder.itemView.setClickable(true);
            holder.itemView.setOnClickListener(view -> listener.onOpen(episode));
            holder.play.setVisibility(View.VISIBLE);
            holder.play.setImageResource(isActive && activeIsPlaying
                    ? R.drawable.ic_pause_24dp : R.drawable.ic_play_arrow_24dp);
        }
    }

    /** The second line of a row: status, date, host, duration, and saved position. */
    @NonNull
    private static String theDetail(@NonNull Holder holder,
                                    @NonNull ArchiveEpisode episode,
                                    @Nullable ArchiveShow saved,
                                    boolean isActive,
                                    boolean activeIsPlaying) {
        android.content.Context ctx = holder.itemView.getContext();
        StringBuilder detail = new StringBuilder();
        if (episode.liveInProgress) {
            detail.append(ctx.getString(R.string.archives_on_air_now));
        } else if (!episode.hasPlayableAudio()) {
            detail.append(ctx.getString(R.string.archives_playlist_only));
        } else if (isActive) {
            detail.append(ctx.getString(activeIsPlaying
                    ? R.string.archives_status_playing : R.string.archives_status_paused));
        } else if (saved != null && saved.played) {
            detail.append(ctx.getString(R.string.archives_status_played));
        } else if (saved != null && saved.lastPositionMs > 0L) {
            detail.append(ctx.getString(R.string.archives_at_position,
                    ArchiveTracklist.formatTheTime(saved.lastPositionMs)));
        }
        if (episode.broadcastDateMs > 0L) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(DateFormat.getMediumDateFormat(ctx)
                    .format(new Date(episode.broadcastDateMs)));
        }
        if (episode.dj != null && !episode.dj.isEmpty()) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(episode.dj);
        }
        long durSec = episode.durationSeconds > 0L
                ? episode.durationSeconds : (saved != null ? saved.durationSeconds : 0L);
        if (durSec > 0L) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(ArchiveDurationFormat.mediaLabel(durSec));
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
        final ProgressBar progress;

        Holder(@NonNull View itemView) {
            super(itemView);
            artwork = itemView.findViewById(R.id.imageEpisodeArtwork);
            play = itemView.findViewById(R.id.imageEpisodePlay);
            title = itemView.findViewById(R.id.textViewEpisodeTitle);
            detail = itemView.findViewById(R.id.textViewEpisodeDetail);
            progress = itemView.findViewById(R.id.progressEpisode);
        }
    }
}
