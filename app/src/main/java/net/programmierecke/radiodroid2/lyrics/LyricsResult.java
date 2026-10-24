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
 * The result of a lyrics lookup.
 */
public class LyricsResult {

    @NonNull
    public final String artist;
    @NonNull
    public final String track;
    @Nullable
    public final String albumName;
    @Nullable
    public final String plainLyrics;
    @Nullable
    public final String syncedLyrics;
    public final boolean instrumental;
    @NonNull
    public final String sourceId;

    public LyricsResult(@NonNull String artist, @NonNull String track, @Nullable String albumName,
                         @Nullable String plainLyrics, @Nullable String syncedLyrics,
                         boolean instrumental, @NonNull String sourceId) {
        this.artist = artist;
        this.track = track;
        this.albumName = albumName;
        this.plainLyrics = plainLyrics;
        this.syncedLyrics = syncedLyrics;
        this.instrumental = instrumental;
        this.sourceId = sourceId;
    }

    /** True when the result carries something worth showing. */
    public boolean hasContent() {
        return instrumental || !isEmpty(plainLyrics) || !isEmpty(syncedLyrics);
    }

    /** True when the result carries time synchronised lyrics. */
    public boolean hasSyncedLyrics() {
        return !isEmpty(syncedLyrics);
    }

    private static boolean isEmpty(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
