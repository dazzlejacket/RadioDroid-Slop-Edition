package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The length of a metadata block of an icy stream.
 *
 * <p>The stream writes one byte before the block. The byte says how many blocks
 * of sixteen bytes the metadata of the stream has. The byte counts up to 255 and
 * is not signed, so a block of more than 127 blocks must not be read as a
 * negative number.</p>
 *
 * <p>The class is pure, so the rule can be checked in a unit test.</p>
 */
public final class IcyMetadataBlock {

    /** The number of bytes of one block of the metadata. */
    private static final int BLOCK_SIZE = 16;

    private IcyMetadataBlock() {
    }

    /**
     * The number of bytes that the metadata block takes, with its length byte.
     *
     * @param lengthByte the byte that the stream wrote before the block.
     * @return the number of bytes to skip, never negative.
     */
    public static int lengthWithHeader(byte lengthByte) {
        int blocks = lengthByte & 0xFF;
        return blocks * BLOCK_SIZE + 1;
    }
}
