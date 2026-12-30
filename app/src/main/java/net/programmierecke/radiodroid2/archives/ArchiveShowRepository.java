package net.programmierecke.radiodroid2.archives;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.database.archive.ArchiveShowDao;

import java.util.List;

/**
 * The broadcasts of the archives that the app remembers.
 *
 * <p>One place owns the memory of the archives: the broadcasts the user
 * played, the place at which every listening stopped, and the broadcasts
 * the user marked as favourites. The rows live in the database of the app,
 * and every write merges with what is already there, so a row that was a
 * favourite before a replay stays a favourite after it.</p>
 */
public class ArchiveShowRepository {

    private final ArchiveShowDao dao;
    private final java.util.concurrent.Executor executor;

    public ArchiveShowRepository(@NonNull Context context) {
        this(RadioDroidDatabase.getDatabase(context).archiveShowDao(),
                RadioDroidDatabase.getDatabase(context).getQueryExecutor());
    }

    ArchiveShowRepository(@NonNull ArchiveShowDao dao,
                          @NonNull java.util.concurrent.Executor executor) {
        this.dao = dao;
        this.executor = executor;
    }

    /** Writes that a broadcast was opened, keeping what the row already had. */
    public void opened(@NonNull final ArchiveEpisode episode, final long positionMs) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> {
            ArchiveShow existing = dao.bySavedId(episode.savedId());
            ArchiveShow show = existing != null ? existing : ArchiveShow.of(episode);
            show.station = episode.station;
            show.showTitle = episode.showTitle;
            show.dj = episode.dj;
            show.description = episode.description;
            show.artworkUrl = episode.artworkUrl;
            show.durationSeconds = episode.durationSeconds;
            show.broadcastDateMs = episode.broadcastDateMs;
            show.webUrl = episode.webUrl;
            show.streamOnly = episode.streamOnly;
            if (positionMs > 0L) {
                show.lastPositionMs = positionMs;
            }
            show.lastPlayedAtMs = now;
            dao.upsert(show);
        });
    }

    /** Writes the place of the listener in one broadcast. */
    public void savePosition(@NonNull final String savedId, final long positionMs) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> dao.savePosition(savedId, positionMs, now));
    }

    /** Writes the place of the listener, duration (when known), and played state. */
    public void saveProgress(@NonNull final String savedId, final long positionMs,
                             final long durationSeconds, final boolean played) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> dao.saveProgress(savedId, positionMs, durationSeconds, played, now));
    }

    /** Marks a broadcast as played or unplayed, creating a row if needed. */
    public void setPlayed(@NonNull final ArchiveEpisode episode, final boolean played) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> {
            ArchiveShow existing = dao.bySavedId(episode.savedId());
            if (existing == null) {
                ArchiveShow show = ArchiveShow.of(episode);
                show.played = played;
                show.lastPlayedAtMs = now;
                dao.upsert(show);
            } else {
                dao.setPlayed(episode.savedId(), played, now);
            }
        });
    }

    /** Resets a broadcast back to the beginning and marks it unplayed. */
    public void resetPosition(@NonNull final String savedId) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> dao.resetPosition(savedId, now));
    }

    /** Returns all remembered broadcasts indexed by savedId; runs on the calling thread. */
    @NonNull
    public java.util.Map<String, ArchiveShow> allSavedMap() {
        List<ArchiveShow> rows = dao.allSaved();
        java.util.Map<String, ArchiveShow> map = new java.util.HashMap<>(rows.size());
        for (ArchiveShow row : rows) {
            map.put(row.savedId, row);
        }
        return map;
    }

    /** Marks a broadcast as a favourite, or takes the mark away. */
    public void setFavorite(@NonNull final ArchiveEpisode episode, final boolean favorite) {
        final long now = System.currentTimeMillis();
        executor.execute(() -> {
            ArchiveShow existing = dao.bySavedId(episode.savedId());
            ArchiveShow show = existing != null ? existing : ArchiveShow.of(episode);
            show.station = episode.station;
            show.showTitle = episode.showTitle;
            show.dj = episode.dj;
            show.description = episode.description;
            show.artworkUrl = episode.artworkUrl;
            show.durationSeconds = episode.durationSeconds;
            show.broadcastDateMs = episode.broadcastDateMs;
            show.webUrl = episode.webUrl;
            show.streamOnly = episode.streamOnly;
            show.favorite = favorite;
            show.addedAtMs = favorite ? now : 0L;
            dao.upsert(show);
        });
    }

    /** The row of one broadcast, or {@code null}; runs on the calling thread. */
    @Nullable
    public ArchiveShow bySavedId(@NonNull String savedId) {
        return dao.bySavedId(savedId);
    }

    /** The broadcasts that the user marked as favourites; runs on the calling thread. */
    @NonNull
    public List<ArchiveShow> favorites() {
        return dao.favorites();
    }

    /** The broadcasts that were played, the last one first; runs on the calling thread. */
    @NonNull
    public List<ArchiveShow> recentlyPlayed(int limit) {
        return dao.recentlyPlayed(limit);
    }

    /** The broadcasts that were begun and not heard to the end; runs on the calling thread. */
    @NonNull
    public List<ArchiveShow> continueListening(int limit) {
        return dao.continueListening(limit);
    }
}
