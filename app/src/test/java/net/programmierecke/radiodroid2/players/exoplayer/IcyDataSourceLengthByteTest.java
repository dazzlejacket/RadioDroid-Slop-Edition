package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import androidx.annotation.Nullable;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

import org.junit.jupiter.api.Test;

import okhttp3.OkHttpClient;

/**
 * The byte of an icy stream that says how long the metadata is.
 *
 * <p>The byte counts up to 255 and is not signed. A byte of 0x80 must not be
 * read as -128, or the source reads before the start of the buffer and hands
 * over bytes that are not there.</p>
 */
class IcyDataSourceLengthByteTest {

    /** The place of the byte that says how long the metadata is. */
    private static final int LENGTH_BYTE_AT = 9;

    /** The first byte behind the metadata. */
    private static final int AUDIO_BEHIND_AT = 2058;

    private final StringBuffer audio = new StringBuffer();

    @Test
    void aLengthByteAboveTheHalfOfTheRangeIsNotNegative() {
        final byte[] buffer = new byte[2061];
        System.arraycopy("OFFSETAUD".getBytes(), 0, buffer, 0, LENGTH_BYTE_AT);
        buffer[LENGTH_BYTE_AT] = (byte) 0x80;
        for (int i = LENGTH_BYTE_AT + 1; i < AUDIO_BEHIND_AT; i++) {
            buffer[i] = 'M';
        }
        System.arraycopy("END".getBytes(), 0, buffer, AUDIO_BEHIND_AT, 3);

        IcyDataSource source = new IcyDataSource(new OkHttpClient(), new TestTransferListener(),
                new TestDataSourceListener());
        source.shoutcastInfo = new ShoutcastInfo();
        source.shoutcastInfo.metadataOffset = 16000;
        source.remainingUntilMetadata = 3;
        source.metadataBytesToSkip = 0;

        source.sendToDataSourceListenersWithoutMetadata(buffer, LENGTH_BYTE_AT - 3,
                buffer.length - (LENGTH_BYTE_AT - 3));

        assertEquals("AUDEND", audio.toString());
        assertEquals(0, source.metadataBytesToSkip);
    }

    @Test
    void theLengthOfTheBlockIsTheNumberOfTheBlocks() {
        assertEquals(1, IcyMetadataBlock.lengthWithHeader((byte) 0));
        assertEquals(2049, IcyMetadataBlock.lengthWithHeader((byte) 0x80));
    }

    private final class TestDataSourceListener implements IcyDataSource.IcyDataSourceListener {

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
            audio.append(new String(buffer, offset, length));
        }
    }

    private static final class TestTransferListener implements TransferListener {

        @Override
        public void onTransferInitializing(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }

        @Override
        public void onTransferStart(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }

        @Override
        public void onBytesTransferred(DataSource source, DataSpec dataSpec, boolean isNetwork,
                                       int bytesTransferred) {
        }

        @Override
        public void onTransferEnd(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }
    }
}
