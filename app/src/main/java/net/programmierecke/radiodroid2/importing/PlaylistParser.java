package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the stations out of a playlist, whatever the format of the playlist
 * is.
 *
 * <p>The format of a playlist is found by looking at its content and not at
 * its name, because the name of a file says nothing about its content. The
 * reader of the format is then chosen and the playlist is read by it.</p>
 *
 * <p>This class is the one place that knows which formats the app can read.
 * A new format is added here and nowhere else, so that the import, the
 * preview and the summary all read every playlist in the same way.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class PlaylistParser {

    private PlaylistParser() {
    }

    /**
     * Reads the stations out of a playlist of an unknown format.
     *
     * @param content the text of the playlist, may be {@code null}.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of the playlist.
     */
    @NonNull
    public static List<ImportStation> parse(@Nullable String content, @Nullable String baseUrl) {
        return parse(content, baseUrl, null);
    }

    /**
     * Reads the stations out of a playlist of an unknown format.
     *
     * @param content      the text of the playlist, may be {@code null}.
     * @param baseUrl      the address the playlist came from, used to resolve
     *                     the relative addresses. May be {@code null}.
     * @param fileNameHint the name of the file, only used to break a tie when
     *                     the content does not name a format. May be
     *                     {@code null}.
     * @return the stations, in the order of the playlist.
     */
    @NonNull
    public static List<ImportStation> parse(@Nullable String content, @Nullable String baseUrl,
                                            @Nullable String fileNameHint) {
        if (content == null) {
            return new ArrayList<>();
        }
        PlaylistFormat format = PlaylistFormatDetector.detect(content, fileNameHint);
        return parseAs(format, content, baseUrl);
    }

    /**
     * Reads the stations out of a playlist of a known format.
     *
     * @param format  the format of the playlist.
     * @param content the text of the playlist, may be {@code null}.
     * @param baseUrl the address the playlist came from, may be {@code null}.
     * @return the stations, in the order of the playlist.
     */
    @NonNull
    public static List<ImportStation> parseAs(@NonNull PlaylistFormat format, @Nullable String content,
                                              @Nullable String baseUrl) {
        if (content == null) {
            return new ArrayList<>();
        }
        switch (format) {
            case PLS:
                return PlsImportParser.parse(withoutByteOrderMark(content), baseUrl);
            case OPML:
                return OpmlImportParser.parse(withoutByteOrderMark(content), baseUrl);
            case JSON:
                return JsonStationParser.parse(withoutByteOrderMark(content), baseUrl);
            case M3U:
            case UNKNOWN:
            default:
                // A text that names no format is read as an M3U playlist: it
                // is the format that holds nothing but the addresses of the
                // streams, and reading it never loses a station.
                return M3uImportParser.parse(withoutByteOrderMark(content), baseUrl);
        }
    }

    /**
     * The text of a playlist without the mark that some editors put at the
     * beginning of a file.
     *
     * <p>The mark is not a part of the playlist. Without this the first
     * address of the playlist would carry it and would not be found, and a
     * file that begins with it would look like a file of an unknown
     * format.</p>
     *
     * @param content the text of the playlist.
     * @return the text without the mark.
     */
    @NonNull
    public static String withoutByteOrderMark(@NonNull String content) {
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            return content.substring(1);
        }
        return content;
    }

    /**
     * Reads the stations out of a playlist of a known format.
     *
     * <p>The formats other than the M3U are read as a text. The reader is
     * read once and the text is given to the reader of the format.</p>
     *
     * @param format  the format of the playlist.
     * @param reader  the reader of the playlist.
     * @param baseUrl the address the playlist came from, may be {@code null}.
     * @return the stations, in the order of the playlist.
     * @throws IOException when the playlist cannot be read.
     */
    @NonNull
    public static List<ImportStation> parseAs(@NonNull PlaylistFormat format, @NonNull Reader reader,
                                              @Nullable String baseUrl) throws IOException {
        if (format == PlaylistFormat.M3U || format == PlaylistFormat.UNKNOWN) {
            return M3uImportParser.parse(reader, baseUrl);
        }
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            text.append(buffer, 0, read);
        }
        return parseAs(format, text.toString(), baseUrl);
    }
}
