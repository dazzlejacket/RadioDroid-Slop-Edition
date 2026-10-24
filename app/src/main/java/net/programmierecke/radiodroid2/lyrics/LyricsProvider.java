/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.lyrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A single source of lyrics.
 *
 * <p>{@link #fetch} is called from a background thread and returns
 * synchronously. It returns {@code null} when the source has no lyrics for
 * the track, and throws when the source itself is unavailable - the caller
 * then continues with the next source of the chain.</p>
 */
public interface LyricsProvider {

    /** The stable id of this provider, used in the UI and in the cache key. */
    @NonNull
    String getId();

    /**
     * Looks up the lyrics of a track.
     *
     * @param artist           the artist as reported by the station.
     * @param track            the track title as reported by the station.
     * @param durationSeconds  the track length, when known.
     * @return the lyrics, or {@code null} when this source has none.
     */
    @Nullable
    LyricsResult fetch(@NonNull String artist, @NonNull String track, @Nullable Integer durationSeconds)
            throws Exception;
}
