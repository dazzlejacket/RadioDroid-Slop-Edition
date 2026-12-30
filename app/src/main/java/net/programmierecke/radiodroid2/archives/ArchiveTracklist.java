package net.programmierecke.radiodroid2.archives;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The tracklist of a historical broadcast, and the song that is heard at a
 * moment of the audio.
 *
 * <p>Only the entries with a real timestamp place a song in the audio; the
 * others are read, never jumped to. The song at a moment is the last entry
 * whose moment lies at or before it — plain logic without Android, so that
 * it is checked in a unit test.</p>
 */
public final class ArchiveTracklist {

    private ArchiveTracklist() {
    }

    /** The song that is heard at a moment of the audio, or {@code null}. */
    @Nullable
    public static ArchiveTrack entryAt(@NonNull List<ArchiveTrack> tracks, long positionMs) {
        int idx = indexAt(tracks, positionMs);
        return idx >= 0 ? tracks.get(idx) : null;
    }

    /** The index of the song heard at a moment of the audio, or {@code -1}. */
    public static int indexAt(@NonNull List<ArchiveTrack> tracks, long positionMs) {
        int heard = -1;
        for (int i = 0; i < tracks.size(); i++) {
            ArchiveTrack track = tracks.get(i);
            if (track.offsetSeconds == null) {
                continue;
            }
            if (track.offsetSeconds * 1000L <= positionMs) {
                heard = i;
            } else {
                break;
            }
        }
        return heard;
    }

    /** True when every entry of the list carries a timestamp. */
    public static boolean allEntriesHaveOffsets(@NonNull List<ArchiveTrack> tracks) {
        for (ArchiveTrack track : tracks) {
            if (!track.hasOffset()) {
                return false;
            }
        }
        return !tracks.isEmpty();
    }

    /** True when every entry can be picked to seek or play directly. */
    public static boolean allEntriesSelectable(@NonNull List<ArchiveTrack> tracks) {
        for (ArchiveTrack track : tracks) {
            if (!track.isSelectable()) {
                return false;
            }
        }
        return !tracks.isEmpty();
    }

    /** The moment as the user reads it: minutes and seconds, hours when they are needed. */
    @NonNull
    public static String formatTheTime(long millis) {
        long total = Math.max(0L, millis) / 1000L;
        long hours = total / 3600L;
        long minutes = (total % 3600L) / 60L;
        long seconds = total % 60L;
        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }
}
