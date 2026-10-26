package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The shapes that the tracks of the SiriusXM channels really have.
 *
 * <p>The examples come from the answer of the xmplaylist service on the 25th
 * of October 2026. They are the shapes that broke: the service does not always
 * put the name of the artist into the field of the artist, and every shape
 * that it does not put there ends up as the name of the artist of the song.
 * </p>
 *
 * <p>The names of the channels and their identifiers were read from the list
 * of the channels of the service at the same time.</p>
 */
public class SiriusXmTrackShapeTest {

    private static NormalizedTrackMetadata fromXmPlaylist(String channelId,
                                                          String channelNumber,
                                                          String stationName,
                                                          String rawTitle,
                                                          String rawArtist) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId("station-uuid")
                .stationName(stationName)
                .rawTitle(rawTitle)
                .rawArtist(rawArtist)
                .album(stationName)
                .source(MetadataSource.XMPLAYLIST)
                .timestamp(1_700_000_000_000L)
                .xmPlaylistChannelId(channelId)
                .channelNumber(channelNumber));
    }

    /**
     * The shapes that the stream of a channel reports.
     */
    private static NormalizedTrackMetadata fromStream(String channelId,
                                                      String channelNumber,
                                                      String stationName,
                                                      String rawTitle) {
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId("station-uuid")
                .stationName(stationName)
                .rawTitle(rawTitle)
                .rawArtist("")
                .album(stationName)
                .source(MetadataSource.STREAM)
                .timestamp(1_700_000_000_000L)
                .xmPlaylistChannelId(channelId)
                .channelNumber(channelNumber));
    }

    /**
     * The identifiers of the channels, as the list of the service names them.
     */
    private static final String PEARL_JAM = "cdc9bee8-9317-37fa-ec8e-464096670c60";
    private static final String E_STREET = "727fa612-6e53-458e-720d-b662dc974e5d";
    private static final String GRATEFUL_DEAD = "067801cb-bb3f-1707-dd21-d77e06bb27c0";
    private static final String PHISH = "0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541";

    // The concert of the artist of the station.

    @Test
    public void theConcertOfPearlJamMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromXmPlaylist(PEARL_JAM, "22", "Pearl Jam Radio",
                "Better Man (Save It For Later)", "5.21.10 New York, NY");

        assertEquals("Better Man (Save It For Later) (5.21.10 New York, NY)",
                result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_INFO, result.getRuleId());
        assertNotNull(result.getConcertInfo());
        assertEquals("5.21.10", result.getConcertInfo().getDateText());
        assertEquals("New York, NY", result.getConcertInfo().getVenueText());
    }

    @Test
    public void theConcertOfPhishMovesIntoTheTitle() {
        NormalizedTrackMetadata result = fromXmPlaylist(PHISH, "29", "Phish Radio",
                "David Bowie", "12.6.19 North Charleston, SC");

        assertEquals("David Bowie (12.6.19 North Charleston, SC)", result.getSongTitle());
        assertEquals("Phish", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_INFO, result.getRuleId());
    }

    @Test
    public void aConcertWithSlashesIsAlsoFound() {
        NormalizedTrackMetadata result = fromXmPlaylist(E_STREET, "20", "E Street Radio",
                "Detroit Medley/I Hear A Train (Live)", "11/5/80 Tempe, AZ");

        assertEquals("Detroit Medley/I Hear A Train (Live) (11/5/80 Tempe, AZ)",
                result.getSongTitle());
        assertEquals("Bruce Springsteen", result.getSongArtist());
        assertNotNull(result.getConcertInfo());
        assertEquals("11/5/80", result.getConcertInfo().getDateText());
    }

    // The album of the song.

    @Test
    public void theAlbumOfTheArtistBecomesTheAlbum() {
        NormalizedTrackMetadata result = fromXmPlaylist(E_STREET, "20", "E Street Radio",
                "Tenth Avenue Freeze-Out REMASTERED", "From \"Born To Run\"");

        assertEquals("Tenth Avenue Freeze-Out REMASTERED", result.getSongTitle());
        assertEquals("Bruce Springsteen", result.getSongArtist());
        assertEquals("Born To Run", result.getAlbum());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_ALBUM, result.getRuleId());
    }

    @Test
    public void theSecondAlbumOfTheArtistIsAlsoFound() {
        NormalizedTrackMetadata result = fromXmPlaylist(E_STREET, "20", "E Street Radio",
                "Hungry Heart REMASTERED", "From \"The River\"");

        assertEquals("Hungry Heart REMASTERED", result.getSongTitle());
        assertEquals("Bruce Springsteen", result.getSongArtist());
        assertEquals("The River", result.getAlbum());
    }

    @Test
    public void anAlbumWithoutAStationKeepsTheAlbumAndMakesNoArtist() {
        NormalizedTrackMetadata result = fromXmPlaylist("", "", "Some Channel",
                "Hungry Heart REMASTERED", "From \"The River\"");

        assertEquals("Hungry Heart REMASTERED", result.getSongTitle());
        assertEquals("", result.getSongArtist());
        assertEquals("The River", result.getAlbum());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_ALBUM, result.getRuleId());
    }

    // The handle of a network.

    @Test
    public void theHandleOfTheArtistBecomesTheArtist() {
        NormalizedTrackMetadata result = fromXmPlaylist(GRATEFUL_DEAD, "23", "Grateful Dead",
                "Stagger Lee", "@GratefulDead");

        assertEquals("Stagger Lee", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_HANDLE, result.getRuleId());
    }

    @Test
    public void theConcertInTheTitleIsFoundWithTheHandleOfTheArtist() {
        NormalizedTrackMetadata result = fromXmPlaylist(GRATEFUL_DEAD, "23", "Grateful Dead",
                "10.25.89 Miami, FL", "@GratefulDead");

        assertEquals("10.25.89 Miami, FL", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
        assertNotNull(result.getConcertInfo());
        assertEquals("10.25.89", result.getConcertInfo().getDateText());
        assertEquals("Miami, FL", result.getConcertInfo().getVenueText());
    }

    @Test
    public void aHandleWithoutAStationKeepsTheNameWithoutTheSign() {
        NormalizedTrackMetadata result = fromXmPlaylist("", "", "Some Channel",
                "Stagger Lee", "@GratefulDead");

        assertEquals("Stagger Lee", result.getSongTitle());
        assertEquals("GratefulDead", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_HANDLE, result.getRuleId());
    }

    // A normal song.

    @Test
    public void aNormalSongKeepsItsArtist() {
        NormalizedTrackMetadata result = fromXmPlaylist(PEARL_JAM, "22", "Pearl Jam Radio",
                "Yellow Ledbetter", "Pearl Jam");

        assertEquals("Yellow Ledbetter", result.getSongTitle());
        assertEquals("Pearl Jam", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_ARTIST_STATION, result.getRuleId());
        assertNull(result.getConcertInfo());
    }

    @Test
    public void aSongOfAnotherArtistIsKept() {
        NormalizedTrackMetadata result = fromXmPlaylist(PEARL_JAM, "22", "Pearl Jam Radio",
                "Higher Than the Sun", "Badfish");

        assertEquals("Higher Than the Sun", result.getSongTitle());
        assertEquals("Badfish", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_EXPLICIT_ARTIST, result.getRuleId());
    }

    // The shapes that the stream of a channel reports.

    /**
     * The stream of the channel of the Grateful Dead writes the concert of
     * the artist in front of the name of the song.
     */
    @Test
    public void theConcertInFrontOfTheSongIsFound() {
        NormalizedTrackMetadata result = fromStream(GRATEFUL_DEAD, "23", "Grateful Dead",
                "Grateful Dead - 1992-12-16 Not Fade Away");

        assertEquals("Not Fade Away", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_DATE_PREFIX, result.getRuleId());
        assertNotNull(result.getConcertInfo());
        assertEquals("1992-12-16", result.getConcertInfo().getDateText());
    }

    @Test
    public void theSecondConcertInFrontOfTheSongIsAlsoFound() {
        NormalizedTrackMetadata result = fromStream(GRATEFUL_DEAD, "23", "Grateful Dead",
                "Grateful Dead - 1992-12-16 Baba O'Riley");

        assertEquals("Baba O'Riley", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_CONCERT_DATE_PREFIX, result.getRuleId());
    }

    /**
     * The place of the concert is not the name of the song.
     */
    @Test
    public void aPlaceBehindTheDateStaysInTheTitle() {
        NormalizedTrackMetadata result = fromStream(GRATEFUL_DEAD, "23", "Grateful Dead",
                "Grateful Dead - 10.25.89 Miami, FL");

        assertEquals("10.25.89 Miami, FL", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
    }

    /**
     * A channel of an artist knows the artist of the song, also when the
     * stream does not name one.
     */
    @Test
    public void theArtistOfTheChannelIsUsedWhenTheStreamNamesNone() {
        NormalizedTrackMetadata result = fromStream(GRATEFUL_DEAD, "23", "Grateful Dead",
                "Not Fade Away");

        assertEquals("Not Fade Away", result.getSongTitle());
        assertEquals("Grateful Dead", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_STATION_ARTIST, result.getRuleId());
    }

    @Test
    public void aStationWithoutAnArtistKeepsTheEmptyArtist() {
        NormalizedTrackMetadata result = fromStream("", "", "Radio Paradise",
                "Not Fade Away");

        assertEquals("Not Fade Away", result.getSongTitle());
        assertEquals("", result.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_UNSPLIT, result.getRuleId());
    }

    // The mapping of the station to the service.

    @Test
    public void theStationIsFoundByItsChannelId() {        NormalizedTrackMetadata result = fromXmPlaylist(PEARL_JAM, "22", "Pearl Jam Radio",
                "Yellow Ledbetter", "Pearl Jam");

        assertTrue(result.isMappedToChannel());
        assertEquals("id:" + PEARL_JAM + ",number:22", result.getMappingStatus());
    }

    @Test
    public void aStationWithoutAChannelIsNotMapped() {
        NormalizedTrackMetadata result = fromXmPlaylist("", "", "Some Channel",
                "Yellow Ledbetter", "Pearl Jam");

        assertTrue(!result.isMappedToChannel());
        assertEquals("unmapped", result.getMappingStatus());
    }
}
