package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * The detection of the concert that some SiriusXM stations put into the field
 * of the artist.
 */
public class ConcertInfoTest {

    @Test
    public void aDateWithDotsIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("10.22.03 Seattle, WA");

        assertNotNull(info);
        assertEquals("10.22.03", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
        assertEquals("10.22.03 Seattle, WA", info.getFullText());
    }

    @Test
    public void aDateWithSlashesIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("12/31/1995 New York, NY");

        assertNotNull(info);
        assertEquals("12/31/1995", info.getDateText());
        assertEquals("New York, NY", info.getVenueText());
    }

    @Test
    public void aDateWithTheYearFirstIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("2003-10-22 Seattle, WA");

        assertNotNull(info);
        assertEquals("2003-10-22", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aVenueWithoutAPlaceIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("5.8.77 Barton Hall");

        assertNotNull(info);
        assertEquals("5.8.77", info.getDateText());
        assertEquals("Barton Hall", info.getVenueText());
    }

    @Test
    public void aDateWithoutAVenueIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("10.22.03");

        assertNotNull(info);
        assertEquals("10.22.03", info.getDateText());
        assertEquals("", info.getVenueText());
        assertEquals("10.22.03", info.getFullText());
    }

    @Test
    public void aDateThatDoesNotExistIsNoConcert() {
        assertNull(ConcertInfo.parse("13.45.99 Seattle, WA"));
        assertNull(ConcertInfo.parse("02.30.24 Seattle, WA"));
        assertNull(ConcertInfo.parse("00.10.03 Seattle, WA"));
    }

    @Test
    public void theDateOfTheTwentiethOfFebruaryIsValidInALeapYear() {
        assertNotNull(ConcertInfo.parse("02.29.24 Somewhere"));
    }

    @Test
    public void anArtistWithANumberIsNoConcert() {
        assertNull(ConcertInfo.parse("Blink 182"));
        assertNull(ConcertInfo.parse("Blink-182"));
        assertNull(ConcertInfo.parse("2 Unlimited"));
        assertNull(ConcertInfo.parse("10,000 Maniacs"));
        assertNull(ConcertInfo.parse("Pearl Jam"));
        assertNull(ConcertInfo.parse("AC/DC"));
        assertNull(ConcertInfo.parse("38 Special"));
    }

    @Test
    public void anEmptyTextIsNoConcert() {
        assertNull(ConcertInfo.parse(null));
        assertNull(ConcertInfo.parse(""));
        assertNull(ConcertInfo.parse("   "));
    }

    @Test
    public void theDateMustBeAtTheStart() {
        assertNull(ConcertInfo.parse("Seattle, WA 10.22.03"));
    }
}
