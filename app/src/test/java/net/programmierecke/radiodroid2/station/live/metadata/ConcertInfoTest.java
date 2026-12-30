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

    // A date that names the month.

    @Test
    public void aDateWithTheNameOfTheMonthIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("Oct 22 2003 Seattle, WA");

        assertNotNull(info);
        assertEquals("Oct 22 2003", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
        assertEquals("Oct 22 2003 Seattle, WA", info.getFullText());
    }

    @Test
    public void aDateWithTheFullNameOfTheMonthIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("October 22, 2003 Seattle, WA");

        assertNotNull(info);
        assertEquals("October 22, 2003", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateWithTheDayInFrontOfTheMonthIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("22 Oct 2003 Seattle, WA");

        assertNotNull(info);
        assertEquals("22 Oct 2003", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateWithTheYearInFrontOfTheMonthIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("2003 Oct 22 Seattle, WA");

        assertNotNull(info);
        assertEquals("2003 Oct 22", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateWithTheYearInFrontOfTheDayIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("2003 22 Oct Seattle, WA");

        assertNotNull(info);
        assertEquals("2003 22 Oct", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateWithTheNameOfTheMonthInSmallLettersIsAConcert() {
        assertNotNull(ConcertInfo.parse("sept 5 1990 Boston, MA"));
        assertNotNull(ConcertInfo.parse("22nd Oct 2003 Boston, MA"));
    }

    @Test
    public void aDateWithTheNameOfTheMonthThatDoesNotExistIsNoConcert() {
        assertNull(ConcertInfo.parse("Feb 30 2003 Seattle, WA"));
        assertNull(ConcertInfo.parse("Foobar 22 2003 Seattle, WA"));
    }

    @Test
    public void aDateWithTheNameOfTheMonthNeedsFourDigitsOfTheYear() {
        assertNull(ConcertInfo.parse("Oct 22 03 Seattle, WA"));
    }

    // The day and the month in the wrong order.

    @Test
    public void aDateWithTheDayBeforeTheMonthIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("22.10.03 Seattle, WA");

        assertNotNull(info);
        assertEquals("22.10.03", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateWithTheLastDayOfTheMonthInFrontIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("31.12.95 Seattle, WA");

        assertNotNull(info);
        assertEquals("31.12.95", info.getDateText());
        assertEquals("Seattle, WA", info.getVenueText());
    }

    @Test
    public void aDateThatCannotBeADateIsNoConcert() {
        // Both numbers are too big to be a month, so no order works.
        assertNull(ConcertInfo.parse("13.45.99 Seattle, WA"));
        assertNull(ConcertInfo.parse("22.13.03 Seattle, WA"));
    }

    // A year at the beginning of the text.

    @Test
    public void aYearWithAVenueBehindItIsAConcert() {
        ConcertInfo info = ConcertInfo.parse("1990 Honolulu");

        assertNotNull(info);
        assertEquals("1990", info.getDateText());
        assertEquals("Honolulu", info.getVenueText());
        assertEquals("1990 Honolulu", info.getFullText());
    }

    @Test
    public void aLonelyYearIsNoConcert() {
        // A lonely year says nothing about a concert.
        assertNull(ConcertInfo.parse("1990"));
        assertNull(ConcertInfo.parse("1990   "));
    }

    @Test
    public void aBandWithAYearInItsNameIsNoConcert() {
        assertNull(ConcertInfo.parse("The 1975"));
        assertNull(ConcertInfo.parse("Blink 182"));
    }

    @Test
    public void theYearOfTheConcertHasToBeAPlausibleOne() {
        assertNull(ConcertInfo.parse("1890 Honolulu"));
        assertNull(ConcertInfo.parse("2190 Honolulu"));
    }

    // The length of the date and the reading of the concert have to agree.

    @Test
    public void theLengthOfTheDateIsTheSameForEveryForm() {
        assertEquals(8, ConcertInfo.datePrefixLength("10.22.03 Seattle, WA"));
        assertEquals(10, ConcertInfo.datePrefixLength("2003-10-22 Seattle, WA"));
        assertEquals(11, ConcertInfo.datePrefixLength("Oct 22 2003 Seattle, WA"));
        assertEquals(16, ConcertInfo.datePrefixLength("October 22, 2003 Seattle, WA"));
        assertEquals(11, ConcertInfo.datePrefixLength("22 Oct 2003 Seattle, WA"));
        assertEquals(4, ConcertInfo.datePrefixLength("1990 Honolulu"));
    }

    @Test
    public void aTextThatIsNoDateHasNoLengthOfTheDate() {
        assertEquals(0, ConcertInfo.datePrefixLength("The 1975"));
        assertEquals(0, ConcertInfo.datePrefixLength("13.45.99 Seattle, WA"));
        assertEquals(0, ConcertInfo.datePrefixLength("1990"));
        assertEquals(0, ConcertInfo.datePrefixLength(""));
        assertEquals(0, ConcertInfo.datePrefixLength(null));
    }
    @Test
    public void venueThenNumericDateIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate("Antwerp, BE 8/30/2006");

        assertNotNull(info);
        assertEquals("8/30/2006", info.getDateText());
        assertEquals("Antwerp, BE", info.getVenueText());
        assertEquals("8/30/2006 Antwerp, BE", info.getFullText());
    }

    @Test
    public void multiWordVenueThenTwoDigitYearIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate("Washington, DC 9/19/98");

        assertNotNull(info);
        assertEquals("9/19/98", info.getDateText());
        assertEquals("Washington, DC", info.getVenueText());
    }

    @Test
    public void multiWordVenueThenMonthNameDateIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate(
                "Red Rocks Amphitheatre, Morrison, CO June 15 2024");

        assertNotNull(info);
        assertEquals("June 15 2024", info.getDateText());
        assertEquals("Red Rocks Amphitheatre, Morrison, CO", info.getVenueText());
    }

    @Test
    public void venueThenImpossibleDateIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE 2/30/2006"));
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE 13/40/2006"));
    }

    @Test
    public void venueWithoutADateIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE"));
        assertNull(ConcertInfo.parseVenueThenDate("The 1975"));
        assertNull(ConcertInfo.parseVenueThenDate("Blink 182"));
    }

    @Test
    public void emptyVenueThenDateTextIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate(null));
        assertNull(ConcertInfo.parseVenueThenDate(""));
        assertNull(ConcertInfo.parseVenueThenDate("   "));
    }

}
