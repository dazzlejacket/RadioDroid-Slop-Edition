package net.programmierecke.radiodroid2.station.add;

import java.util.Locale;

/**
 * What the name of the kind of a document says about the document.
 *
 * <p>The name is the only hint that the app has about a stream that it did
 * not ask for itself. A stream answers with a name of a kind, and the name
 * tells whether the answer is a radio stream or something else - a page of a
 * website, a picture of an advertisement or a video.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class StreamType {

    /** The document is a radio stream. */
    public static final int AUDIO = 0;

    /** The document is a list of the parts of a stream. */
    public static final int PLAYLIST = 1;

    /** The document is something else, for example a page or a picture. */
    public static final int OTHER = 2;

    private StreamType() {
    }

    /**
     * Reads the kind of a document out of the name of its kind.
     *
     * <p>An answer without a name of a kind is treated as a stream, because
     * a bare mount of a server of streams often names nothing at all. A
     * document that names itself as a page, a script, a picture or a video
     * is never a stream.</p>
     *
     * @param contentType the name of the kind of the document, may be null.
     * @return one of {@link #AUDIO}, {@link #PLAYLIST} or {@link #OTHER}.
     */
    public static int of(String contentType) {
        if (contentType == null) {
            return AUDIO;
        }
        String type = contentType.trim().toLowerCase(Locale.US);
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) {
            type = type.substring(0, semicolon).trim();
        }
        if (type.isEmpty()) {
            return AUDIO;
        }
        if (type.startsWith("audio/")) {
            return AUDIO;
        }
        if (isPlaylist(type)) {
            return PLAYLIST;
        }
        // The lists of the parts of a stream were named above and are not
        // streams themselves. What is left here is a stream that the server
        // names in an unusual way.
        if (type.equals("application/ogg")
                || type.equals("application/x-ogg")
                || type.equals("video/mp2t")) {
            return AUDIO;
        }
        return OTHER;
    }

    /**
     * Whether the name of the kind names a list of the parts of a stream.
     *
     * @param contentType the name of the kind of the document, may be null.
     * @return true when the document is a playlist.
     */
    public static boolean isPlaylist(String contentType) {
        if (contentType == null) {
            return false;
        }
        String type = contentType.trim().toLowerCase(Locale.US);
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) {
            type = type.substring(0, semicolon).trim();
        }
        return type.equals("application/vnd.apple.mpegurl")
                || type.equals("application/x-mpegurl")
                || type.equals("application/x-mpegurlurl")
                || type.equals("audio/mpegurl")
                || type.equals("audio/x-mpegurl")
                || type.equals("application/pls+xml");
    }

    /**
     * Whether the document may be played as a radio stream.
     *
     * <p>A playlist of the parts of a stream may not: the player would have
     * to read it first, and the answer of a mount that names a playlist is
     * not the sound of the station.</p>
     *
     * @param contentType the name of the kind of the document, may be null.
     * @return true when the document is a radio stream.
     */
    public static boolean isPlayable(String contentType) {
        return of(contentType) == AUDIO;
    }

    /**
     * Whether the name of the kind names a document that is certainly not a
     * radio stream.
     *
     * <p>The pages of a website and the pictures of an advertisement are the
     * two things that a search of a page of a website finds most often. They
     * must never be taken for a stream.</p>
     *
     * @param contentType the name of the kind of the document, may be null.
     * @return true when the document is certainly something else.
     */
    public static boolean isCertainlyOther(String contentType) {
        if (contentType == null) {
            return false;
        }
        String type = contentType.trim().toLowerCase(Locale.US);
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) {
            type = type.substring(0, semicolon).trim();
        }
        if (type.isEmpty()) {
            return false;
        }
        if (type.startsWith("text/html") || type.startsWith("image/")) {
            return true;
        }
        if (type.startsWith("video/")) {
            // A transport stream of a radio station is named video/mp2t and
            // is a stream. Everything else of that kind is a video.
            return !type.equals("video/mp2t");
        }
        if (type.startsWith("text/") || type.startsWith("application/javascript")
                || type.startsWith("application/xhtml")) {
            return true;
        }
        return false;
    }
}
