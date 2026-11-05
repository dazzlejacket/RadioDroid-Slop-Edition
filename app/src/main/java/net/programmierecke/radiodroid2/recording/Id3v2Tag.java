package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * The tag of the name of a song in a file of audio.
 *
 * <p>An MP3 file can carry the name of the song, the name of the artist and
 * the name of the album in a tag at its beginning. The tag is written before
 * the audio, and the audio itself is not touched: every byte of the
 * broadcast of the station stays in the file, and the tag sits in front of
 * it.</p>
 *
 * <p>The tag is written at the beginning of the recording, because a file
 * that is written into the collection of the media of the system cannot be
 * changed afterwards. The tag therefore knows what was known when the
 * recording began: the name of the programme, the name of the station and the
 * moment of the recording. The names of the songs of the recording are in the
 * cue sheet next to the file, because a station says them while the recording
 * runs.</p>
 *
 * <p>The class has no Android dependency, so that the rules can be checked in
 * a unit test.</p>
 */
public final class Id3v2Tag {

    /** The name of the album of a recording of RadioDroid. */
    public static final String THE_ALBUM = "RadioDroid";

    /** The encoding of the texts of the tag: UTF-8. */
    private static final byte UTF8 = 0x03;

    private final String title;
    private final String artist;
    private final String album;
    private final String comment;

    /**
     * A tag for a recording.
     *
     * @param title   the name of the recording.
     * @param artist  the name of the artist of the recording.
     * @param album   the name of the album of the recording.
     * @param comment a word about the recording.
     */
    public Id3v2Tag(@Nullable String title, @Nullable String artist,
                    @Nullable String album, @Nullable String comment) {
        this.title = clean(title);
        this.artist = clean(artist);
        this.album = clean(album);
        this.comment = clean(comment);
    }

    /**
     * The bytes of the tag.
     *
     * @return the bytes that are written in front of the audio.
     */
    @NonNull
    public byte[] toBytes() {
        final ByteArrayOutputStream frames = new ByteArrayOutputStream();
        addATextFrame(frames, "TIT2", title);
        addATextFrame(frames, "TPE1", artist);
        addATextFrame(frames, "TALB", album);
        addATextFrame(frames, "COMM", comment);

        final byte[] body = frames.toByteArray();
        final ByteArrayOutputStream tag = new ByteArrayOutputStream();
        tag.write('I');
        tag.write('D');
        tag.write('3');
        tag.write(0x03); // the version 2.3
        tag.write(0x00); // no flags
        tag.write(0x00); // the size is written in four bytes
        writeTheSize(tag, body.length);
        tag.write(body, 0, body.length);
        return tag.toByteArray();
    }

    /**
     * Whether the tag says anything at all.
     *
     * @return true when the tag has a text in it.
     */
    public boolean saysSomething() {
        return !title.isEmpty() || !artist.isEmpty() || !album.isEmpty() || !comment.isEmpty();
    }

    /**
     * Writes a frame with a text in it.
     */
    private static void addATextFrame(@NonNull ByteArrayOutputStream out,
                                       @NonNull String name, @NonNull String text) {
        if (text.isEmpty()) {
            return;
        }
        final byte[] content = text.getBytes(StandardCharsets.UTF_8);
        out.write(name.charAt(0));
        out.write(name.charAt(1));
        out.write(name.charAt(2));
        out.write(name.charAt(3));
        // The size of a frame of the version 2.3 is a plain number of four
        // bytes, and not the safe size of the header.
        out.write((content.length + 1) >> 24);
        out.write((content.length + 1) >> 16);
        out.write((content.length + 1) >> 8);
        out.write(content.length + 1);
        out.write(0x00); // no flags
        out.write(0x00);
        out.write(UTF8);
        out.write(content, 0, content.length);
    }

    /**
     * Writes the size of the tag.
     *
     * <p>The size of the header is written in four bytes that hold seven bits
     * each, so that a byte of the audio can never look like the end of the
     * tag.</p>
     */
    private static void writeTheSize(@NonNull ByteArrayOutputStream out, int size) {
        out.write((size >> 21) & 0x7F);
        out.write((size >> 14) & 0x7F);
        out.write((size >> 7) & 0x7F);
        out.write(size & 0x7F);
    }

    /**
     * The size of the tag.
     *
     * @param title   the name of the recording.
     * @param artist  the name of the artist of the recording.
     * @param album   the name of the album of the recording.
     * @param comment a word about the recording.
     * @return the number of bytes that the tag takes.
     */
    public static int theSizeOf(@Nullable String title, @Nullable String artist,
                                 @Nullable String album, @Nullable String comment) {
        return new Id3v2Tag(title, artist, album, comment).toBytes().length;
    }

    /**
     * The name of the artist of a recording of a station.
     *
     * <p>The name of a station is the name of the artist of the recording:
     * a radio station plays the music of many artists, and the name of the
     * station is the name that the recording has.</p>
     */
    @NonNull
    public static String theArtistOf(@Nullable String stationName) {
        final String clean = clean(stationName);
        return clean.isEmpty() ? THE_ALBUM : clean;
    }

    /**
     * Removes the characters that have no place in a tag.
     */
    @NonNull
    private static String clean(@Nullable String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\u0000", "").trim();
    }
}
