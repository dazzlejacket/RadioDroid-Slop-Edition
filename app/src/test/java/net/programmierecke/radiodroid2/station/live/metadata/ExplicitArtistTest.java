package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The shapes that the field of the artist can have.
 */
public class ExplicitArtistTest {

    @Test
    public void anEmptyFieldIsEmpty() {
        ExplicitArtist result = ExplicitArtist.parse("   ");

        assertEquals(ExplicitArtist.Kind.EMPTY, result.getKind());
        assertTrue(result.isEmpty());
        assertEquals("", result.getValue());
    }

    @Test
    public void aNullFieldIsEmpty() {
        ExplicitArtist result = ExplicitArtist.parse(null);

        assertEquals(ExplicitArtist.Kind.EMPTY, result.getKind());
    }

    @Test
    public void aNameIsAnArtist() {
        ExplicitArtist result = ExplicitArtist.parse("Bruce Springsteen");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
        assertEquals("Bruce Springsteen", result.getValue());
        assertNull(result.getConcertInfo());
    }

    @Test
    public void aDateIsAConcert() {
        ExplicitArtist result = ExplicitArtist.parse("5.21.10 New York, NY");

        assertEquals(ExplicitArtist.Kind.CONCERT, result.getKind());
        assertNotNull(result.getConcertInfo());
        assertEquals("5.21.10", result.getConcertInfo().getDateText());
        assertEquals("New York, NY", result.getConcertInfo().getVenueText());
    }

    @Test
    public void anAlbumIsAnAlbum() {
        ExplicitArtist result = ExplicitArtist.parse("From \"Born To Run\"");

        assertEquals(ExplicitArtist.Kind.ALBUM, result.getKind());
        assertEquals("Born To Run", result.getValue());
    }

    @Test
    public void anAlbumInSmallLettersIsAlsoAnAlbum() {
        ExplicitArtist result = ExplicitArtist.parse("from \"The River\"");

        assertEquals(ExplicitArtist.Kind.ALBUM, result.getKind());
        assertEquals("The River", result.getValue());
    }

    @Test
    public void aBandThatStartsWithFromIsAnArtist() {
        // "From First to Last" is a band and not the album "First to Last".
        ExplicitArtist result = ExplicitArtist.parse("From First to Last");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
        assertEquals("From First to Last", result.getValue());
    }

    @Test
    public void aHandleIsAHandle() {
        ExplicitArtist result = ExplicitArtist.parse("@GratefulDead");

        assertEquals(ExplicitArtist.Kind.HANDLE, result.getKind());
        assertEquals("GratefulDead", result.getHandleName());
    }

    @Test
    public void aHandleWithADotIsAHandle() {
        ExplicitArtist result = ExplicitArtist.parse("@the.rolling.stones");

        assertEquals(ExplicitArtist.Kind.HANDLE, result.getKind());
        assertEquals("the.rolling.stones", result.getHandleName());
    }

    @Test
    public void aNameWithSpacesAfterAHandleIsAnArtist() {
        // A handle has no spaces, so this is a name and not a handle.
        ExplicitArtist result = ExplicitArtist.parse("@Home Movie Heroin");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
    }

    @Test
    public void aNumberIsNotAConcert() {
        // The text must start with a date that really exists.
        ExplicitArtist result = ExplicitArtist.parse("Blink 182");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
    }

    @Test
    public void aDateThatDoesNotExistIsNotAConcert() {
        ExplicitArtist result = ExplicitArtist.parse("13.45.99");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
    }

    @Test
    public void aDateWithTheNameOfTheMonthIsAConcert() {
        ExplicitArtist result = ExplicitArtist.parse("Oct 22 2003 Seattle, WA");

        assertEquals(ExplicitArtist.Kind.CONCERT, result.getKind());
        assertEquals("Oct 22 2003", result.getConcertInfo().getDateText());
        assertEquals("Seattle, WA", result.getConcertInfo().getVenueText());
    }

    @Test
    public void aYearWithAVenueIsAConcert() {
        ExplicitArtist result = ExplicitArtist.parse("1990 Honolulu");

        assertEquals(ExplicitArtist.Kind.CONCERT, result.getKind());
        assertEquals("1990", result.getConcertInfo().getDateText());
        assertEquals("Honolulu", result.getConcertInfo().getVenueText());
    }

    @Test
    public void aBandWithAYearInItsNameIsAnArtist() {
        // "The 1975" is a band and not a concert.
        ExplicitArtist result = ExplicitArtist.parse("The 1975");

        assertEquals(ExplicitArtist.Kind.ARTIST, result.getKind());
        assertEquals("The 1975", result.getValue());
    }
}
