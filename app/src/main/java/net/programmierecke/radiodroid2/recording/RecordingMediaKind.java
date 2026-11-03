package net.programmierecke.radiodroid2.recording;

import java.util.Locale;

/**
 * The collection of MediaStore a recording belongs to.
 *
 * <p>MediaStore keeps the audio in one collection and the video in another,
 * and it refuses an entry whose type does not fit: a file of the type
 * "video/mp2t" cannot be put into the collection of the audio. A recording of
 * a transport stream therefore belongs into the collection of the video, and
 * the list of the recordings has to look in both collections.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a
 * unit test.</p>
 */
public enum RecordingMediaKind {

    /** The collection of the audio: "content://media/external/audio/media". */
    AUDIO,

    /** The collection of the video: "content://media/external/video/media". */
    VIDEO;

    /**
     * The kind that belongs to a type of a file.
     *
     * <p>Everything that is not a video is audio. A type that is not known
     * belongs to the audio, because that is the collection that the app has
     * always written into.</p>
     *
     * @param mimeType the type of the file, for example "audio/mpeg".
     * @return the kind.
     */
    public static RecordingMediaKind of(String mimeType) {
        if (mimeType == null) {
            return AUDIO;
        }

        final String type = mimeType.trim().toLowerCase(Locale.US);

        if (type.startsWith("video/")) {
            return VIDEO;
        }

        return AUDIO;
    }

    /**
     * Whether the kind is the collection of the video.
     *
     * @return true when the kind is {@link #VIDEO}.
     */
    public boolean isVideo() {
        return this == VIDEO;
    }
}
