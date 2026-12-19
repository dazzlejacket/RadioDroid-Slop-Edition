package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;

/** The text list of the songs written beside a recording. */
public final class RecordingSideCar {
    public static final String MIME_TYPE = "text/plain";
    public static final String EXTENSION = ".cue.txt";

    private RecordingSideCar() {
    }

    @NonNull
    public static String fileNameFor(@NonNull String recordingName) {
        if (recordingName.endsWith(EXTENSION)) {
            return recordingName;
        }
        if (recordingName.endsWith(".cue")) {
            return recordingName + ".txt";
        }
        return recordingName + EXTENSION;
    }
}
