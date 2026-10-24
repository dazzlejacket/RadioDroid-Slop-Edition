package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The name of a recording file.
 *
 * <p>A recording that only carries the name of the station is hard to find
 * later. When the station reports the artist and the title of the track, the
 * name of the file carries them, so that the recording can be found again
 * with the name of the song.</p>
 *
 * <p>The class is pure, so the rules of the file names can be checked in a
 * unit test.</p>
 */
public final class RecordingFileNaming {

    /** The characters that are not allowed in the name of a file. */
    private static final String ILLEGAL_CHARACTERS = "/\\:*?\"<>|";

    /** The longest name that is used, so that the file system accepts it. */
    public static final int MAX_NAME_LENGTH = 120;

    private RecordingFileNaming() {
    }

    /**
     * Builds the name of a recording file.
     *
     * @param stationName  the name of the station.
     * @param artist       the artist of the track, or {@code null}.
     * @param track        the title of the track, or {@code null}.
     * @param timestamp    the time of the recording.
     * @return the name of the file, without a file extension.
     */
    @NonNull
    public static String buildName(@Nullable String stationName, @Nullable String artist,
                                   @Nullable String track, long timestamp) {
        String artistPart = clean(artist);
        String trackPart = clean(track);
        String stationPart = clean(stationName);

        StringBuilder builder = new StringBuilder();
        if (!artistPart.isEmpty()) {
            builder.append(artistPart);
            if (!trackPart.isEmpty()) {
                builder.append(" - ");
            }
        }
        if (!trackPart.isEmpty()) {
            builder.append(trackPart);
        } else if (!stationPart.isEmpty()) {
            builder.append(stationPart);
        }

        if (builder.length() == 0) {
            builder.append("RadioDroid");
        }

        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date(timestamp));
        String name = builder + " (" + stamp + ")";
        return trimToLimit(name);
    }

    /**
     * Removes the characters that a file name must not carry.
     */
    @NonNull
    public static String clean(@Nullable String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (ILLEGAL_CHARACTERS.indexOf(c) >= 0 || Character.isISOControl(c)) {
                builder.append('_');
            } else {
                builder.append(c);
            }
        }
        return builder.toString().trim();
    }

    /**
     * Shortens a name so that it stays inside the limit.
     */
    @NonNull
    private static String trimToLimit(@NonNull String name) {
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }
        return name.substring(0, MAX_NAME_LENGTH);
    }
}
