package net.programmierecke.radiodroid2.database.archive;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

/**
 * A historical broadcast that the app remembers.
 *
 * <p>The table holds the broadcasts that the user has played or marked as a
 * favourite, together with the place at which the listening stopped. A
 * broadcast is remembered by the id of its source, so the row survives a
 * restart and the list of "continue listening" is always at hand. The
 * archive itself keeps the audio; the app keeps only the address and the
 * place of the listener, and never a copy of the broadcast.</p>
 */
@Entity(tableName = "archive_shows")
public class ArchiveShow {

    /** The id of the episode inside its source, prefixed with the source. */
    @PrimaryKey
    @ColumnInfo(name = "savedId")
    @NonNull
    public String savedId = "";

    /** The stable name of the source. */
    @ColumnInfo(name = "source")
    @NonNull
    public String source = "";

    /** The name of the station as the user reads it. */
    @ColumnInfo(name = "station")
    @NonNull
    public String station = "";

    /** The title of the show or of the broadcast. */
    @ColumnInfo(name = "showTitle")
    @NonNull
    public String showTitle = "";

    /** The host of the show, when the source names one. */
    @ColumnInfo(name = "dj")
    @Nullable
    public String dj;

    /** The original description of the broadcast, when there is one. */
    @ColumnInfo(name = "description")
    @Nullable
    public String description;

    /** The address of the audio, seekable. */
    @ColumnInfo(name = "audioUrl")
    @NonNull
    public String audioUrl = "";

    /** The address of the picture, when there is one. */
    @ColumnInfo(name = "artworkUrl")
    @Nullable
    public String artworkUrl;

    /** The length of the audio in seconds, when the source knows it. */
    @ColumnInfo(name = "durationSeconds")
    public long durationSeconds = 0L;

    /** The moment at which the broadcast was on the air, when it is known. */
    @ColumnInfo(name = "broadcastDateMs")
    public long broadcastDateMs = 0L;

    /** Where the requested part of the audio begins in the file, in seconds. */
    @ColumnInfo(name = "offsetSeconds")
    public long offsetSeconds = 0L;

    /** The page of the broadcast on the web, for reference only. */
    @ColumnInfo(name = "webUrl")
    @Nullable
    public String webUrl;

    /** True when the source says the broadcast may only be streamed. */
    @ColumnInfo(name = "streamOnly")
    public boolean streamOnly = false;

    /** Whether the user marked the broadcast as a favourite. */
    @ColumnInfo(name = "favorite")
    public boolean favorite = false;

    /** When the user marked the broadcast as a favourite. */
    @ColumnInfo(name = "addedAtMs")
    public long addedAtMs = 0L;

    /** The place at which the listening stopped, in the audio file. */
    @ColumnInfo(name = "lastPositionMs")
    public long lastPositionMs = 0L;

    /** When the broadcast was played the last time. */
    @ColumnInfo(name = "lastPlayedAtMs")
    public long lastPlayedAtMs = 0L;

    /** True when the listener finished or manually marked this broadcast as played. */
    @ColumnInfo(name = "played", defaultValue = "0")
    public boolean played = false;

    /** The row of an episode, with the place of the listener at the beginning. */
    @NonNull
    public static ArchiveShow of(@NonNull ArchiveEpisode episode) {
        ArchiveShow show = new ArchiveShow();
        show.savedId = episode.savedId();
        show.source = episode.source.key;
        show.station = episode.station;
        show.showTitle = episode.showTitle;
        show.dj = episode.dj;
        show.description = episode.description;
        show.audioUrl = episode.audioUrl;
        show.artworkUrl = episode.artworkUrl;
        show.durationSeconds = episode.durationSeconds;
        show.broadcastDateMs = episode.broadcastDateMs;
        show.offsetSeconds = episode.offsetSeconds;
        show.webUrl = episode.webUrl;
        show.streamOnly = episode.streamOnly;
        return show;
    }

    /** The episode that this row stands for, with the place of the listener. */
    @NonNull
    public ArchiveEpisode toEpisode() {
        ArchiveSource kind = ArchiveSource.byKey(source);
        return new ArchiveEpisode(savedId.substring(kind == null ? 0 : kind.key.length() + 1),
                kind == null ? ArchiveSource.INTERNET_ARCHIVE : kind,
                station, showTitle, dj, description, audioUrl, artworkUrl,
                durationSeconds, broadcastDateMs, offsetSeconds, webUrl, streamOnly);
    }

    /** True when the listening has begun and stopped in the middle. */
    public boolean hasProgress() {
        return lastPositionMs > 0L;
    }
}
