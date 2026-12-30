package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Reading a song name back the way a service wrote it.
 */
class SongIdentityTest {

    @Test void quotesAreStripped() {
        assertEquals("Greylock Mansion - Catafalque",
                SongIdentity.clean("'Greylock Mansion - Catafalque'"));
    }

    @Test void entitiesAreReadBack() {
        assertEquals("Uśmiechajcie się dziewczęta",
                SongIdentity.decodeEntities("U&#347;miechajcie si&#281; dziewcz&#281;ta"));
    }

    @Test void aNameInTheWrongEncodingIsReadBack() {
        // The bytes of "é" and "ü" read as Latin-1 and written as UTF-8.
        assertEquals("Café", SongIdentity.repairEncoding("CafÃ©"));
        assertEquals("Müller", SongIdentity.repairEncoding("MÃ¼ller"));
    }

    @Test void aCorrectNameIsNotChanged() {
        assertEquals("Café", SongIdentity.repairEncoding("Café"));
        assertEquals("Björk", SongIdentity.repairEncoding("Björk"));
        assertEquals("Gravity’s Pull", SongIdentity.repairEncoding("Gravity’s Pull"));
    }

    @Test void spacesArePutIntoOneShape() {
        assertEquals("Artist - Title", SongIdentity.collapseSpaces("  Artist   -   Title "));
    }

    @Test void theIdentityIgnoresTheCase() {
        assertEquals(SongIdentity.key("Greylock Mansion - Catafalque"),
                SongIdentity.key("greylock mansion - catafalque"));
    }

    @Test void theIdentityIgnoresADroppedApostrophe() {
        // Measured on KEXP 2026-12-29: the stream wrote "Gravitys Pull"
        // while the station API wrote "Gravity’s Pull".
        assertEquals(SongIdentity.key("Gravity’s Pull"), SongIdentity.key("Gravitys Pull"));
        assertEquals(SongIdentity.key("Don't Stop"), SongIdentity.key("Dont Stop"));
    }

    @Test void anEmptyTextStaysEmpty() {
        assertEquals("", SongIdentity.clean(null));
        assertEquals("", SongIdentity.clean("   "));
    }

    @Test void aQuotedNameAndItsEscapedFormAreTheSameSong() {
        // The station writes the name in quotes and escapes the quotes inside
        // the name. The stream and the platform of the station alternate
        // between the two shapes of the same song.
        String plain = "Lazy [US, Outsider] (1985): It's also strangely ambitious";
        String quoted = "'Lazy [US, Outsider] (1985): It\\'s also strangely ambitious'";
        assertEquals(SongIdentity.key(plain), SongIdentity.key(quoted));
        assertEquals(plain, SongIdentity.clean(quoted));
    }

    @Test void aBackslashThatIsNotBeforeAQuoteStays() {
        assertEquals("AC\\DC", SongIdentity.clean("AC\\DC"));
        assertEquals("back\\slash", SongIdentity.unescapeBackslashes("back\\slash"));
    }

    @Test void theQuotesInsideANameStay() {
        assertEquals("Rock 'n' Roll", SongIdentity.clean("'Rock \\'n\\' Roll'"));
    }
}
