package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.annotation.Nullable;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

import okhttp3.OkHttpClient;


/**
 * The removal of the metadata frames out of the bytes of an icy stream.
 *
 * <p>The machine that takes the metadata out is the class
 * {@link IcyFrameStripper}. The tests of this class show that the data source
 * hands the audio of the stream to the listener and nothing else.</p>
 */
class IcyDataSourceTest {
    private static IcyDataSource icyDataSource;
    private static StringBuffer transferredBytesWithoutMetadata;

    /** How many bytes of audio lie between two metadata frames. */
    private static final int METADATA_OFFSET = 18;

    @BeforeAll
    public static void setup() {
        icyDataSource = new IcyDataSource(new OkHttpClient(), new TestTransferListener(), new TestDataSourceListener());
        icyDataSource.shoutcastInfo = new ShoutcastInfo();
        icyDataSource.shoutcastInfo.metadataOffset = METADATA_OFFSET;
    }

    @BeforeEach
    void init() {
        transferredBytesWithoutMetadata = new StringBuffer();
        icyDataSource.shoutcastInfo.metadataOffset = METADATA_OFFSET;
        icyDataSource.setFrameStripper(new IcyFrameStripper(METADATA_OFFSET));
    }

    @Test
    void sendToDataSourceListenersWithoutMetadata_canHandleMultipleMetadataFrames() {
        // Eighteen bytes of audio, a metadata frame of one block, eighteen
        // bytes of audio, a metadata frame of five blocks, five bytes of
        // audio.
        final byte[] buffer = concat(
                "audio1audio2audio3".getBytes(),
                new byte[]{1},
                "METADATAMETADATA".getBytes(),
                "audio4audio5audio6".getBytes(),
                new byte[]{5},
                metadataOfFiveBlocks(),
                "audio7".getBytes());

        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.length);

        assertEquals("audio1audio2audio3audio4audio5audio6audio7",
                transferredBytesWithoutMetadata.toString());
    }

    @Test
    void sendToDataSourceListenersWithoutMetadata_canHandleIncompleteMetaDataFrames() {
        // Eighteen bytes of audio, a metadata frame of one block that is cut
        // after four bytes.
        final byte[] buffer = concat(
                "audio1audio2audio3".getBytes(),
                new byte[]{1},
                "META".getBytes());

        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.length);

        // The audio is there, and the four bytes of the metadata are gone.
        assertEquals("audio1audio2audio3", transferredBytesWithoutMetadata.toString());
    }

    @Test
    void sendToDataSourceListenersWithoutMetadata_canHandleInterruptedMetadata() {
        sendToDataSourceListenersWithoutMetadata_canHandleIncompleteMetaDataFrames();

        // The rest of the metadata, and then the audio that follows it.
        final byte[] buffer = concat(
                "DATAMETADATA".getBytes(),
                "audio4audio5audio6".getBytes(),
                new byte[]{1},
                "METADATAMETADATA".getBytes(),
                "audio7".getBytes());

        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.length);

        assertEquals("audio1audio2audio3audio4audio5audio6audio7",
                transferredBytesWithoutMetadata.toString());
    }

    @Test
    void sendToDataSourceListenersWithoutMetadata_canHandleInterruptedAudioData() {
        sendToDataSourceListenersWithoutMetadata_canHandleMultipleMetadataFrames();

        final byte[] buffer = "audio8".getBytes();
        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.length);

        assertEquals("audio1audio2audio3audio4audio5audio6audio7audio8",
                transferredBytesWithoutMetadata.toString());
    }

    /**
     * The bytes of the stream arrive in pieces that cut the metadata frame,
     * so that the machine has to remember how much of the metadata is left.
     *
     * <p>When the machine forgets it, the audio that follows the metadata is
     * short, and a recording of the stream is a file that no player reads.</p>
     */
    @Test
    void sendToDataSourceListenersWithoutMetadata_keepsEveryByteOfTheAudio() {
        final byte[] whole = concat(
                "audio1audio2audio3".getBytes(),
                new byte[]{1},
                "METADATAMETADATA".getBytes(),
                "audio4audio5audio6".getBytes(),
                new byte[]{1},
                "METADATAMETADATA".getBytes(),
                "audio7audio8".getBytes());

        final StringBuffer expected = new StringBuffer();
        expected.append(new String(whole, 0, 18));
        expected.append(new String(whole, 35, 18));
        expected.append(new String(whole, 70, 12));

        // The stream arrives in pieces of every size.
        for (int piece = 1; piece <= whole.length; piece++) {
            transferredBytesWithoutMetadata = new StringBuffer();
            icyDataSource.setFrameStripper(new IcyFrameStripper(METADATA_OFFSET));

            for (int offset = 0; offset < whole.length; offset += piece) {
                final int length = Math.min(piece, whole.length - offset);
                icyDataSource.sendToDataSourceListenersWithoutMetadata(whole, offset, length);
            }

            assertEquals(expected.toString(), transferredBytesWithoutMetadata.toString(),
                    "the audio is wrong when the stream arrives in pieces of " + piece);
        }
    }

    /**
     * The metadata of a frame of five blocks: five blocks of sixteen bytes.
     *
     * @return the eighty bytes of the metadata.
     */
    private static byte[] metadataOfFiveBlocks() {
        final byte[] metadata = new byte[5 * 16];
        for (int i = 0; i < metadata.length; i++) {
            metadata[i] = 'M';
        }
        return metadata;
    }

    private static byte[] concat(byte[]... parts) {        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }

        final byte[] result = new byte[length];
        int at = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, at, part.length);
            at += part.length;
        }
        return result;
    }

    static class TestDataSourceListener implements IcyDataSource.IcyDataSourceListener {

        @Override
        public void onDataSourceConnected() {

        }

        @Override
        public void onDataSourceConnectionLost() {

        }

        @Override
        public void onDataSourceConnectionLostIrrecoverably() {

        }

        @Override
        public void onDataSourceShoutcastInfo(@Nullable ShoutcastInfo shoutcastInfo) {

        }

        @Override
        public void onDataSourceStreamLiveInfo(StreamLiveInfo streamLiveInfo) {

        }

        @Override
        public void onDataSourceBytesRead(byte[] buffer, int offset, int length) {
            transferredBytesWithoutMetadata.append(new String(buffer, offset,length));
        }
    }

    static class TestTransferListener implements TransferListener {

        @Override
        public void onTransferInitializing(DataSource source, DataSpec dataSpec, boolean isNetwork) {

        }

        @Override
        public void onTransferStart(DataSource source, DataSpec dataSpec, boolean isNetwork) {

        }

        @Override
        public void onBytesTransferred(DataSource source, DataSpec dataSpec, boolean isNetwork, int bytesTransferred) {

        }

        @Override
        public void onTransferEnd(DataSource source, DataSpec dataSpec, boolean isNetwork) {

        }
    }

}
