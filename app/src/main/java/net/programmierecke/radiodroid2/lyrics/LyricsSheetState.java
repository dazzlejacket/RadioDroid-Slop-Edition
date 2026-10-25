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

import java.util.regex.Pattern;

/**
 * The decision what the lyrics sheet shows for a track.
 *
 * <p>The logic lives outside of the Android class so that it can be unit
 * tested: the sheet only has to ask for the state and to render it.</p>
 */
public final class LyricsSheetState {

    /**
     * The state of the sheet.
     */
    public enum State {
        /** No artist or no track title, so there is nothing to look up. */
        NO_TRACK,
        /** The lookup is running. */
        LOADING,
        /** The lyrics were found. */
        FOUND,
        /** No provider has the lyrics of this track. */
        NOT_FOUND
    }

    /** The time codes of the LRC format, for example "[01:23.45]". */
    private static final Pattern TIME_CODE =
            Pattern.compile("\\[(?:\\d+:)?\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]");

    private LyricsSheetState() {
    }

    /**
     * True when the station reported both an artist and a track title.
     */
    public static boolean hasTrackInfo(@Nullable String artist, @Nullable String track) {
        return !isEmpty(artist) && !isEmpty(track);
    }

    /**
     * The state of the sheet before the lookup starts.
     */
    @NonNull
    public static State initialState(@Nullable String artist, @Nullable String track) {
        return hasTrackInfo(artist, track) ? State.LOADING : State.NO_TRACK;
    }

    /**
     * The state of the sheet after the lookup finished.
     */
    @NonNull
    public static State stateAfterLookup(@Nullable String artist, @Nullable String track,
                                         @Nullable LyricsResult result) {
        if (!hasTrackInfo(artist, track)) {
            return State.NO_TRACK;
        }
        if (result != null && result.hasContent()) {
            return State.FOUND;
        }
        return State.NOT_FOUND;
    }

    /**
     * The text that is shown to the user.
     *
     * <p>The plain lyrics are preferred. When only the time synchronised
     * lyrics are available, the time codes are removed, because they are
     * meaningless without a player that follows them.</p>
     */
    @NonNull
    public static String lyricsText(@Nullable LyricsResult result) {
        if (result == null) {
            return "";
        }
        if (!isEmpty(result.plainLyrics)) {
            return result.plainLyrics.trim();
        }
        return stripTimeCodes(result.syncedLyrics);
    }

    /**
     * Removes the time codes of the LRC format and the empty lines.
     */
    @NonNull
    private static String stripTimeCodes(@Nullable String syncedLyrics) {
        if (isEmpty(syncedLyrics)) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (String line : syncedLyrics.split("\\r?\\n")) {
            String text = TIME_CODE.matcher(line).replaceAll("").trim();
            if (text.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(text);
        }
        return builder.toString();
    }

    private static boolean isEmpty(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
