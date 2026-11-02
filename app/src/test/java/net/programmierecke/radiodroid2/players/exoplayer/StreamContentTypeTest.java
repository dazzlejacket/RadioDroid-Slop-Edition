package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The type of the content of a stream.
 *
 * <p>An address without an extension - the address of a station of a playlist
 * of a server of a television, for example - must keep the type that the
 * caller gave. Without it the player gets no type at all and refuses to open
 * the stream.</p>
 */
class StreamContentTypeTest {

    private static final String DEFAULT_TYPE = "audio/mpeg";

    @Test
    void theTypeOfTheAddressIsUsedWhenTheAddressTellsOne() {
        assertEquals("audio/mpeg",
                StreamContentType.choose("audio/mpeg", DEFAULT_TYPE));
    }

    @Test
    void theGivenTypeIsKeptWhenTheAddressTellsNothing() {
        assertEquals(DEFAULT_TYPE, StreamContentType.choose(null, DEFAULT_TYPE));
    }

    @Test
    void theGivenTypeIsKeptWhenTheAddressTellsAnEmptyType() {
        assertEquals(DEFAULT_TYPE, StreamContentType.choose("", DEFAULT_TYPE));
    }

    @Test
    void theTypeOfTheAddressWinsOverTheGivenType() {
        assertEquals("audio/aac",
                StreamContentType.choose("audio/aac", DEFAULT_TYPE));
    }
}
