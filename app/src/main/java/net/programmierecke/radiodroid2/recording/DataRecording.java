package net.programmierecke.radiodroid2.recording;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Date;

/**
 * A recording that was saved.
 */
public class DataRecording {
    /** The name of the file, with its extension. */
    public String Name = "";

    /** The time of the recording. */
    @Nullable
    public Date Time;

    /** The place of the file, when the system holds it. */
    @Nullable
    public Uri Uri;

    /** How many bytes the file holds. */
    public long Size;

    /** The type of the file. */
    @Nullable
    public String MimeType;

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DataRecording)) {
            return false;
        }

        final DataRecording that = (DataRecording) other;

        if (Uri != null && that.Uri != null) {
            return Uri.equals(that.Uri);
        }

        return Name.equals(that.Name);
    }

    @Override
    public int hashCode() {
        return (Uri != null) ? Uri.hashCode() : Name.hashCode();
    }

    @NonNull
    @Override
    public String toString() {
        return Name;
    }
}
