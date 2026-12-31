package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that turn the text of a station into the name of the song and the
 * name of the artist.
 */
public class TrackMetadataNormalizerTest {

    private static NormalizedTrackMetadata fromStream(String rawTitle) {
        return fromStream(rawTitle, "", null);
    }

    private static NormalizedTrackMetadata fromStream(String rawTitle, String stationName) {
        return fromStream(rawTitle, stationName, null);
    }

    private static NormalizedTrackMetadata fromStream(String rawTitle,
                                                     String stationName,
                                                     String rawArtist) {
        NormalizedTrackMetadata.Builder builder = new NormalizedTrackMetadata.Builder()
                .stationId("station-uuid")
                .stationName(stationName)
                .rawTitle(rawTitle)
                .rawArtist(rawArtist)
                .source(rawArtist == null ? MetadataSource.STREAM : MetadataSource.STREAM_ID3)
                .timestamp(1_700_000_000_000L);
        return TrackMetadataNormalizer.normalize(builder);
    }

    // The examples of the task.

    @Test
    public void artistDashSongBecomesTitleAndArtist() {
        NormalizedTrackMetadata result = fromStream("Robin Trower - Love By Any Other Name");

        assertEquals("Love By Any Other Name", result.getSongTitle());
        assertEquals("Robin Trower", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_ARTIST_TRACK_SEPARATOR, result.getRuleId());
    }

    @Test
    public void trailingSpaceIsRemoved() {
        NormalizedTrackMetadata result = fromStream("Brownie - Get Loose ");

        assertEquals("Get Loose", result.getSongTitle());
        assertEquals("Brownie", result.getSongArtist());
    }

    @Test
    public void featuredArtistIsKept() {
        NormalizedTrackMetadata result =
                fromStream("Special EFX featuring Chieli Minucci - Marbella");

        assertEquals("Marbella", result.getSongTitle());
        assertEquals("Special EFX featuring Chieli Minucci", result.getSongArtist());
    }

    @Test
    public void songByArtistWithProviderSuffixBecomesTitleAndArtist() {
        NormalizedTrackMetadata result = fromStream(
                "Rebel Rouser by Bert Kaempfert - Classic Vinyl on walmradio.com",
                "Classic Vinyl HD");

        assertEquals("Rebel Rouser", result.getSongTitle());
        assertEquals("Bert Kaempfert", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_STATION_SUFFIX, result.getStationRuleId());
    }

    @Test
    public void titleWithNumberAndCommaIsKept() {
        NormalizedTrackMetadata result = fromStream("Kings of Leon - 100,000 People");

        assertEquals("100,000 People", result.getSongTitle());
        assertEquals("Kings of Leon", result.getSongArtist());
    }

    // The shape of the rules.

    @Test
    public void songByArtistWithoutSeparatorIsSplit() {
        NormalizedTrackMetadata result = fromStream("Rebel Rouser by Bert Kaempfert");

        assertEquals("Rebel Rouser", result.getSongTitle());
        assertEquals("Bert Kaempfert", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_BY_ARTIST, result.getRuleId());
    }

    @Test
    public void titleWithByThatIsNoArtistIsNotSplit() {
        NormalizedTrackMetadata result = fromStream("Stand by Me");

        assertEquals("Stand by Me", result.getSongTitle());
        assertEquals("", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_UNSPLIT, result.getRuleId());
    }

    @Test
    public void aBigByBelongsToTheTitle() {
        NormalizedTrackMetadata result = fromStream("Robin Trower - Love By Any Other Name");

        assertEquals("Love By Any Other Name", result.getSongTitle());
        assertEquals("Robin Trower", result.getSongArtist());
    }

    @Test
    public void theChannelIsRemovedFromTheFront() {
        NormalizedTrackMetadata result =
                fromStream("SiriusXM Hits 1 - Robin Trower - Love By Any Other Name",
                        "SiriusXM Hits 1");

        assertEquals("Love By Any Other Name", result.getSongTitle());
        assertEquals("Robin Trower", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_STATION_PREFIX, result.getStationRuleId());
    }

    @Test
    public void aChannelWithoutAnArtistLeavesNoArtist() {
        NormalizedTrackMetadata result =
                fromStream("SiriusXM Hits 1 - Love By Any Other Name", "SiriusXM Hits 1");

        assertEquals("Love By Any Other Name", result.getSongTitle());
        assertEquals("", result.getSongArtist());
    }

    @Test
    public void aHyphenInASongIsNotASeparator() {
        NormalizedTrackMetadata result = fromStream("AC-DC - T.N.T.");

        assertEquals("T.N.T.", result.getSongTitle());
        assertEquals("AC-DC", result.getSongArtist());
    }

    @Test
    public void aSongWithAHyphenIsNotSplit() {
        NormalizedTrackMetadata result = fromStream("Sun-Screen");

        assertEquals("Sun-Screen", result.getSongTitle());
        assertEquals("", result.getSongArtist());
    }

    @Test
    public void aNumberInFrontIsNotAnArtist() {
        NormalizedTrackMetadata result = fromStream("12. Song Of The Day");

        assertEquals("12. Song Of The Day", result.getSongTitle());
        assertEquals("", result.getSongArtist());
    }

    @Test
    public void theRawValuesAreKept() {
        NormalizedTrackMetadata result =
                fromStream("Robin Trower - Love By Any Other Name", "Some Station");

        assertEquals("Robin Trower - Love By Any Other Name", result.getRawTitle());
        assertEquals("Some Station", result.getStationName());
        assertEquals("station-uuid", result.getStationId());
    }

    @Test
    public void anEmptyTitleIsNotATrack() {
        NormalizedTrackMetadata result = fromStream("", "Some Station");

        assertEquals("", result.getSongTitle());
        assertEquals("", result.getSongArtist());
        assertFalse(result.hasSong());
        assertEquals(TrackMetadataNormalizer.RULE_EMPTY, result.getRuleId());
        assertEquals("Some Station", result.getDisplayTitle());
    }

    @Test
    public void aSongThatIsKnownFromAnotherSourceTurnsTheTextAround() {
        NormalizedTrackMetadata result = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Some Station")
                        .rawTitle("Love By Any Other Name - Robin Trower")
                        .source(MetadataSource.STREAM)
                        .knownArtist("Robin Trower")
                        .timestamp(1L));

        assertEquals("Love By Any Other Name", result.getSongTitle());
        assertEquals("Robin Trower", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_TRACK_ARTIST_SEPARATOR, result.getRuleId());
        assertEquals(NormalizationConfidence.HIGH, result.getConfidence());
    }

    // The concert of the artist of the station.

    @Test
    public void theConcertOfPearlJamRadioMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Around The Bend", "Pearl Jam Radio", "10.22.03 Seattle, WA");

        assertEquals("Around The Bend (10.22.03 Seattle, WA)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_INFO, result.getRuleId());
        assertNotNull(result.getConcertInfo());
        assertEquals("10.22.03", result.getConcertInfo().getDateText());
        assertEquals("Seattle, WA", result.getConcertInfo().getVenueText());
    }

    @Test
    public void theConcertOfPhishRadioMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Tweezer", "Phish Radio", "12/31/1995 New York, NY");

        assertEquals("Tweezer (12/31/1995 New York, NY)", result.getSongTitle());
        assertEquals("Phish", result.getSongArtist());
    }

    @Test
    public void theConcertOfGratefulDeadMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Truckin'", "Grateful Dead Channel", "5.8.77 Barton Hall");

        assertEquals("Truckin' (5.8.77 Barton Hall)", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
    }

    @Test
    public void theConcertOfEStreetRadioMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Born to Run", "E Street Radio", "09.19.78 Passaic, NJ");

        assertEquals("Born to Run (09.19.78 Passaic, NJ)", result.getSongTitle());
        assertEquals("Bruce Springsteen", result.getSongArtist());
    }

    @Test
    public void theConcertOfU2RadioMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Sunday Bloody Sunday", "U2 X-Radio", "06.05.83 Denver, CO");

        assertEquals("Sunday Bloody Sunday (06.05.83 Denver, CO)", result.getSongTitle());
        assertEquals("U2", result.getSongArtist());
    }

    @Test
    public void theArtistOfTheStationIsNotChanged() {
        NormalizedTrackMetadata result = fromStream("Alive", "Pearl Jam Radio", "Pearl Jam");

        assertEquals("Alive", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
    }

    @Test
    public void aGuestArtistIsNotChanged() {
        NormalizedTrackMetadata result = fromStream("Song Title", "Pearl Jam Radio", "Guest Artist");

        assertEquals("Song Title", result.getSongTitle());
        assertEquals("Guest Artist", result.getSongArtist());
    }

    @Test
    public void anotherStationIsNotChanged() {
        NormalizedTrackMetadata result = fromStream("Song Title", "Radio Paradise", "10.22.03 Seattle, WA");

        assertEquals("Song Title", result.getSongTitle());
        assertEquals("10.22.03 Seattle, WA", result.getSongArtist());
    }

    @Test
    public void theConcertIsNotPutInTheTitleTwice() {
        NormalizedTrackMetadata result = fromStream(
                "Around The Bend (10.22.03 Seattle, WA)", "Pearl Jam Radio", "10.22.03 Seattle, WA");

        assertEquals("Around The Bend (10.22.03 Seattle, WA)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
    }

    @Test
    public void aDateThatDoesNotExistIsNotAConcert() {
        NormalizedTrackMetadata result = fromStream("Song Title", "Pearl Jam Radio", "13.45.99 Seattle, WA");

        assertEquals("Song Title", result.getSongTitle());
        assertEquals("13.45.99 Seattle, WA", result.getSongArtist());
        assertNull(result.getConcertInfo());
    }

    @Test
    public void anArtistWithANumberIsNotAConcert() {
        NormalizedTrackMetadata result = fromStream("Song Title", "Pearl Jam Radio", "Blink 182");

        assertEquals("Song Title", result.getSongTitle());
        assertEquals("Blink 182", result.getSongArtist());
        assertNull(result.getConcertInfo());
    }

    @Test
    public void theConcertIsAlsoFoundInTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Around The Bend - 10.22.03 Seattle, WA", "Pearl Jam Radio", null);

        assertEquals("Around The Bend (10.22.03 Seattle, WA)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_INFO, result.getRuleId());
    }

    @Test
    public void theStationIsFoundByItsChannelId() {
        NormalizedTrackMetadata result = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationId("194adbca-34d6-cb94-b153-3488ee563308")
                        .stationName("SiriusXM Hits 1")
                        .rawTitle("Around The Bend")
                        .rawArtist("10.22.03 Seattle, WA")
                        .source(MetadataSource.XMPLAYLIST)
                        .timestamp(1L));

        // SiriusXM Hits 1 is not a station of an artist, so nothing is changed.
        assertEquals("Around The Bend", result.getSongTitle());
        assertEquals("10.22.03 Seattle, WA", result.getSongArtist());
    }

    @Test
    public void theStationIsFoundByItsChannelNumber() {
        NormalizedTrackMetadata result = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Some Name")
                        .channelNumber("22")
                        .rawTitle("Around The Bend")
                        .rawArtist("10.22.03 Seattle, WA")
                        .source(MetadataSource.XMPLAYLIST)
                        .timestamp(1L));

        assertEquals("Around The Bend (10.22.03 Seattle, WA)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
    }

    @Test
    public void theTextForTheNotificationHoldsTheSongAndTheArtist() {
        NormalizedTrackMetadata result = fromStream("Robin Trower - Love By Any Other Name");

        assertEquals("Love By Any Other Name - Robin Trower", result.getTrackAndArtist());
        assertEquals("Love By Any Other Name", result.getDisplayTitle());
        assertEquals("Robin Trower", result.getDisplaySubtitle());
    }

    @Test
    public void theConfidenceIsReported() {
        NormalizedTrackMetadata result = fromStream("Robin Trower - Love By Any Other Name");

        assertTrue(result.getConfidence().getValue() > 0);
        assertEquals(TrackMetadataNormalizer.RULE_ARTIST_TRACK_SEPARATOR, result.getRuleId());
    }

    // The channels of the artists that were added to the list.

    @Test
    public void theConcertOfANewChannelMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Around The Bend", "The Beatles Channel", "22 Oct 2003 London");

        assertEquals("Around The Bend (22 Oct 2003 London)", result.getSongTitle());
        assertEquals("The Beatles", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_INFO, result.getRuleId());
        assertNotNull(result.getConcertInfo());
        assertEquals("22 Oct 2003", result.getConcertInfo().getDateText());
        assertEquals("London", result.getConcertInfo().getVenueText());
    }

    @Test
    public void theArtistIsReadFromTheNameOfTheStation() {
        // The name of the station names the act, and the list knows the act.
        NormalizedTrackMetadata result = fromStream(
                "Alive", "Tom Petty Radio HD", null);

        assertEquals("Alive", result.getSongTitle());
        assertEquals("Tom Petty", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_STATION_ARTIST, result.getRuleId());
    }

    @Test
    public void aChannelOfAGenreKeepsTheArtistThatTheStationSent() {
        // "Classic Rock" is not an act of the list, so no artist is made up.
        NormalizedTrackMetadata result = fromStream(
                "Song Title", "Classic Rock Radio", "10.22.03 Seattle, WA");

        assertEquals("Song Title", result.getSongTitle());
        assertEquals("10.22.03 Seattle, WA", result.getSongArtist());
        assertNull(result.getConcertInfo());
    }

    @Test
    void mappedAndRecognizedTitlesKeepTheirExplicitFields() {
        for (MetadataSource source : new MetadataSource[]{MetadataSource.CUSTOM_URL, MetadataSource.SRM}) {
            NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                    new NormalizedTrackMetadata.Builder().source(source).stationName("My station")
                            .rawTitle("My station - A Song by Someone").rawArtist(""));
            assertEquals("My station - A Song by Someone", track.getSongTitle());
            assertEquals("", track.getSongArtist());
        }
    }

    @Test
    void stripsQuotesAndWfmuShowStationSuffixFromByArtistTitle() {
        NormalizedTrackMetadata kinks = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU 91.1 FM")
                        .rawTitle("\"Moments\" by The Kinks on Surface Noise on WFMU")
                        .source(MetadataSource.STREAM));

        assertEquals("Moments", kinks.getSongTitle());
        assertEquals("The Kinks", kinks.getSongArtist());

        NormalizedTrackMetadata stevens = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU 91.1 FM")
                        .rawTitle("\"Don't Be Shy\" by Cat Stevens on Surface Noise on WFMU")
                        .source(MetadataSource.STREAM));

        assertEquals("Don't Be Shy", stevens.getSongTitle());
        assertEquals("Cat Stevens", stevens.getSongArtist());
    }
    @Test
    public void tenClubVenueAndDateBeforeTheTrailingArtistBecomesConcertInformation() {
        NormalizedTrackMetadata result = fromStream(
                "Hunger Strike - Antwerp, BE 8/30/2006 - Pearl Jam", "Ten Club Radio");

        assertEquals("Hunger Strike (8/30/2006 Antwerp, BE)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals("", result.getAlbum());
        assertEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, result.getRuleId());
        assertNotNull(result.getConcertInfo());
        assertEquals("8/30/2006", result.getConcertInfo().getDateText());
        assertEquals("Antwerp, BE", result.getConcertInfo().getVenueText());
    }

    @Test
    public void tenClubSecondCapturedSampleUsesTheSameShape() {
        NormalizedTrackMetadata result = fromStream(
                "Alive - Washington, DC 9/19/98 - Pearl Jam", "Pearl Jam Ten Club Radio");

        assertEquals("Alive (9/19/98 Washington, DC)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertNotNull(result.getConcertInfo());
        assertEquals("9/19/98", result.getConcertInfo().getDateText());
        assertEquals("Washington, DC", result.getConcertInfo().getVenueText());
    }

    @Test
    public void tenClubContinuousMixTitleKeepsItsJoiner() {
        NormalizedTrackMetadata result = fromStream(
                "Save You > Once - Mexico City, MX 12/09/05 - Pearl Jam", "Ten Club Radio");

        assertEquals("Save You > Once (12/09/05 Mexico City, MX)", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertNotNull(result.getConcertInfo());
        assertEquals("12/09/05", result.getConcertInfo().getDateText());
        assertEquals("Mexico City, MX", result.getConcertInfo().getVenueText());
    }

    @Test
    public void tenClubMiddleTextWithoutADateIsKeptAsTheAlbumContext() {
        NormalizedTrackMetadata result = fromStream(
                "In Hiding - Yield - Pearl Jam", "Ten Club Radio");

        assertEquals("In Hiding", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals("Yield", result.getAlbum());
        assertNull(result.getConcertInfo());
    }

    @Test
    public void trailingArtistWithoutContextIsAcceptedOnlyOnTheStationOfThatArtist() {
        NormalizedTrackMetadata result = fromStream("Alive - Pearl Jam", "Ten Club Radio");

        assertEquals("Alive", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, result.getRuleId());
    }

    @Test
    public void anotherTrailingArtistDoesNotActivateTheTenClubReadingOnGenericStation() {
        NormalizedTrackMetadata result = fromStream(
                "Black - Ten - Temple of the Dog", "Classic Rock Radio");

        assertFalse(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST.equals(result.getRuleId()));
    }

    @Test
    public void extraDashesStayAmbiguousRatherThanCorruptingAPossibleTitle() {
        NormalizedTrackMetadata result = fromStream(
                "Crazy Mary - Live - Chicago, IL 7/9/98 - Pearl Jam", "Ten Club Radio");

        assertFalse(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST.equals(result.getRuleId()));
    }

}
