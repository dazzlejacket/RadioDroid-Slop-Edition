package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Takes the metadata frames out of the bytes of an icy stream.
 *
 * <p>The bytes of an icy stream carry the metadata of the stream between the
 * audio: after every {@code metaint} bytes of audio comes one byte that says
 * how many blocks of sixteen bytes the metadata has, and then the metadata
 * itself. The metadata is not audio, so a file that carries it is not a file
 * that a player reads.</p>
 *
 * <p>The player never sees those bytes, because Media3 takes them out while
 * it reads. The ring buffer keeps the raw bytes of the stream, so the bytes
 * that come out of it have to be cleaned before they are written into a
 * file.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class IcyFrameStripper {

    /**
     * Receives the audio of the stream.
     */
    public interface AudioSink {
        /**
         * Takes a piece of the audio of the stream.
         *
         * @param data   the bytes of the stream.
         * @param offset the first byte of the piece.
         * @param length how many bytes the piece has.
         * @throws IOException when the piece could not be taken.
         */
        void onAudio(@NonNull byte[] data, int offset, int length) throws IOException;
    }

    /**
     * Receives the metadata of the stream.
     *
     * <p>The metadata is not audio, so it does not go into a file of a
     * recording. A capture of a stream wants to know it nevertheless: the
     * name of the song that plays at a place of the recording is the
     * metadata that the stream sent at that place.</p>
     */
    public interface MetadataSink {
        /**
         * Takes the metadata block of the stream.
         *
         * @param data   the bytes of the block, without the byte that says
         *               how long the block is. The padding of the block is
         *               still in it, and the parser of the metadata takes it
         *               away.
         * @param length how many bytes the block has.
         * @throws IOException when the block could not be taken.
         */
        void onMetadata(@NonNull byte[] data, int length) throws IOException;
    }

    /** The state of the machine: it is in the audio of the stream. */
    private static final int STATE_AUDIO = 0;

    /** The state of the machine: the next byte says how long the metadata is. */
    private static final int STATE_LENGTH = 1;

    /** The state of the machine: the metadata is being skipped. */
    private static final int STATE_METADATA = 2;

    private final int metaint;

    /** Where the metadata of the stream is given, when anybody wants it. */
    private final MetadataSink metadataSink;

    /** The bytes of the metadata block that is being read at the moment. */
    private final byte[] metadataBuffer = new byte[255 * 16];

    private int state = STATE_AUDIO;
    private int audioRemaining;
    private int metadataRemaining;
    private int metadataLength;

    /**
     * @param metaint how many bytes of audio lie between two metadata frames.
     *                Zero means that the stream carries no metadata.
     */
    public IcyFrameStripper(int metaint) {
        this(metaint, null);
    }

    /**
     * @param metaint      how many bytes of audio lie between two metadata
     *                     frames. Zero means that the stream carries no
     *                     metadata.
     * @param metadataSink where the metadata of the stream is given, or
     *                     {@code null} when nobody wants it.
     */
    public IcyFrameStripper(int metaint, MetadataSink metadataSink) {
        this.metaint = Math.max(0, metaint);
        this.metadataSink = metadataSink;
        this.audioRemaining = this.metaint;
    }

    /**
     * Whether the stream carries metadata at all.
     */
    public boolean hasMetadata() {
        return metaint > 0;
    }

    /**
     * Writes the audio bytes of the stream into a target, and leaves the
     * metadata out.
     *
     * <p>The machine keeps its place between the calls, so a stream can be
     * cleaned in pieces.</p>
     *
     * @param data   the bytes of the stream.
     * @param offset the first byte.
     * @param length how many bytes.
     * @param out    where the audio bytes are written.
     * @return how many bytes of audio were written.
     * @throws IOException when the target could not be written.
     */
    public int strip(@NonNull byte[] data, int offset, int length,
                     @NonNull OutputStream out) throws IOException {
        return strip(data, offset, length,
                (bytes, start, count) -> out.write(bytes, start, count));
    }

    /**
     * Writes the audio bytes of the stream to a sink, and leaves the
     * metadata out.
     *
     * <p>The machine keeps its place between the calls, so a stream can be
     * cleaned in pieces. The pieces are the audio of the stream; the bytes of
     * the metadata are never given away, and no byte of the audio is left
     * out.</p>
     *
     * @param data   the bytes of the stream.
     * @param offset the first byte.
     * @param length how many bytes.
     * @param sink   where the audio bytes are given.
     * @return how many bytes of audio were given.
     * @throws IOException when the sink could not be written.
     */
    public int strip(@NonNull byte[] data, int offset, int length,
                     @NonNull AudioSink sink) throws IOException {
        if (metaint <= 0) {
            // The stream carries no metadata, so every byte is audio.
            if (length <= 0) {
                return 0;
            }
            sink.onAudio(data, offset, length);
            return length;
        }

        int index = offset;
        int remaining = length;
        int written = 0;

        while (remaining > 0) {
            switch (state) {
                case STATE_AUDIO: {
                    final int take = Math.min(remaining, audioRemaining);
                    if (take > 0) {
                        sink.onAudio(data, index, take);
                        written += take;
                        index += take;
                        remaining -= take;
                        audioRemaining -= take;
                    }
                    if (audioRemaining == 0) {
                        state = STATE_LENGTH;
                    }
                    break;
                }
                case STATE_LENGTH: {
                    // The byte says how many blocks of sixteen bytes the
                    // metadata has. The byte itself is not audio either.
                    final int blocks = data[index] & 0xFF;
                    metadataRemaining = blocks * 16;
                    metadataLength = 0;
                    index++;
                    remaining--;
                    state = (metadataRemaining > 0) ? STATE_METADATA : STATE_AUDIO;
                    if (metadataRemaining == 0) {
                        audioRemaining = metaint;
                    }
                    break;
                }
                case STATE_METADATA: {
                    final int take = Math.min(remaining, metadataRemaining);
                    if (metadataSink != null && take > 0) {
                        // The bytes of the block are kept, so that they can be
                        // given away when the block is complete. The block is
                        // at most 255 blocks of sixteen bytes long.
                        System.arraycopy(data, index, metadataBuffer, metadataLength, take);
                        metadataLength += take;
                    }
                    metadataRemaining -= take;
                    index += take;
                    remaining -= take;
                    if (metadataRemaining == 0) {
                        state = STATE_AUDIO;
                        audioRemaining = metaint;
                        if (metadataSink != null && metadataLength > 0) {
                            metadataSink.onMetadata(metadataBuffer, metadataLength);
                        }
                        metadataLength = 0;
                    }
                    break;
                }
                default:
                    remaining = 0;
                    break;
            }
        }

        return written;
    }

    /**
     * The place where the next byte of audio starts, counted from the
     * beginning of the stream that this machine reads.
     *
     * <p>The place is only known when the machine stands at the start of an
     * audio segment, which is the case right after a metadata frame.</p>
     *
     * @return true when the machine stands at the start of an audio segment.
     */
    public boolean atAudioSegmentStart() {
        return metaint > 0 && state == STATE_AUDIO && audioRemaining == metaint;
    }
}
