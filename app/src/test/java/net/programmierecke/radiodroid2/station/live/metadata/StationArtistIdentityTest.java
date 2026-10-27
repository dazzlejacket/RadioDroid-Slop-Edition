package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The artist that belongs to a station, and the rules that read it out of the
 * name of the station.
 */
public class StationArtistIdentityTest {

    /**
     * The identifiers of the channels at the xmplaylist service.
     */
    private static final String PEARL_JAM = "cdc9bee8-9317-37fa-ec8e-464096670c60";
    private static final String E_STREET = "727fa612-6e53-458e-720d-b662dc974e5d";
    private static final String GRATEFUL_DEAD = "067801cb-bb3f-1707-dd21-d77e06bb27c0";
    private static final String PHISH = "0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541";
    private static final String U2 = "a4b7a4f7-af96-3ae6-53df-f78ff9ac9aab";
    private static final String THE_BEATLES = "20801778-3df2-d607-eab5-e03de0ca7815";

    @Test
    public void theChannelIdFindsTheStation() {
        StationArtistIdentity identity = StationArtistIdentity.Registry.find(PEARL_JAM, "", "");

        assertNotNull(identity);
        assertEquals("Pearl Jam", identity.getArtist());
        assertEquals("22", identity.getChannelNumber());
    }

    @Test
    public void theChannelIdIsFoundWithoutTheCase() {
        StationArtistIdentity identity =
                StationArtistIdentity.Registry.find(PEARL_JAM.toUpperCase(), "", "");

        assertNotNull(identity);
        assertEquals("Pearl Jam", identity.getArtist());
    }

    @Test
    public void theChannelNumberFindsTheStation() {
        StationArtistIdentity identity = StationArtistIdentity.Registry.find("", "20", "");

        assertNotNull(identity);
        assertEquals("Bruce Springsteen", identity.getArtist());
        assertEquals(E_STREET, identity.getChannelId());
    }

    @Test
    public void theNameOfTheStationFindsTheStation() {
        assertEquals("Pearl Jam", artistOf("Pearl Jam Radio"));
        assertEquals("Bruce Springsteen", artistOf("E Street Radio"));
        assertEquals("Grateful Dead", artistOf("Grateful Dead"));
        assertEquals("Phish", artistOf("Phish Radio"));
        assertEquals("U2", artistOf("U2 X-Radio"));
    }

    @Test
    public void theNameOfTheStationIsFoundInEveryShape() {
        // The name is compared without the spaces and in small letters.
        assertEquals("Pearl Jam", artistOf("pearljamradio"));
        assertEquals("Pearl Jam", artistOf("Pearl Jam Radio HD"));
        assertEquals("Grateful Dead", artistOf("Grateful Dead Channel"));
        assertEquals("Phish", artistOf("Phish Radio XM"));
        assertEquals("U2", artistOf("U2 X Radio"));
        assertEquals("Bob Marley", artistOf("Bob Marley's Tuff Gong"));
        assertEquals("The Beatles", artistOf("The Beatles Channel"));
    }

    @Test
    public void everyChannelOfTheListIsFound() {
        // The list of the reference, with the number of the channel and the
        // act that plays on it.
        assertChannel("4", "Life with John Mayer", "John Mayer");
        assertChannel("12", "The Kelly Clarkson Connection", "Kelly Clarkson");
        assertChannel("18", "The Beatles Channel", "The Beatles");
        assertChannel("19", "Bob Marley's Tuff Gong", "Bob Marley");
        assertChannel("20", "E Street Radio", "Bruce Springsteen");
        assertChannel("22", "Pearl Jam Radio", "Pearl Jam");
        assertChannel("23", "Grateful Dead", "Grateful Dead");
        assertChannel("24", "Radio Margaritaville", "Jimmy Buffett");
        assertChannel("29", "Phish Radio", "Phish");
        assertChannel("30", "Dave Matthews Band Radio", "Dave Matthews Band");
        assertChannel("31", "Tom Petty Radio", "Tom Petty");
        assertChannel("32", "U2 X-Radio", "U2");
        assertChannel("38", "Ozzy's Boneyard", "Ozzy Osbourne");
        assertChannel("42", "Maximum Metallica", "Metallica");
        assertChannel("43", "Rock The Bells Radio", "LL Cool J");
        assertChannel("45", "Shade 45", "Eminem");
        assertChannel("505", "Talking Heads Radio", "Talking Heads");
        assertChannel("711", "Petty's Buried Treasure", "Tom Petty");
        assertChannel("735", "Steve Aoki's Remix Radio", "Steve Aoki");
        assertChannel("736", "A State of Armin", "Armin van Buuren");
        assertChannel("737", "Experts Only Radio", "John Summit");
        assertChannel("738", "One World Radio", "Armin van Buuren");
        assertChannel("757", "The Tragically Hip Radio", "The Tragically Hip");
    }

    @Test
    public void theNameOfTheStationNamesTheActWhenTheListKnowsIt() {
        // The act is only taken when the list knows it, so a channel of a
        // genre never becomes an artist.
        assertEquals("Pearl Jam", artistOf("Pearl Jam Radio"));
        assertEquals("Phish", artistOf("Phish Radio HD"));
        assertEquals("The Beatles", artistOf("The Beatles Channel"));
        assertEquals("Metallica", artistOf("Metallica Radio"));
        assertEquals("Bob Marley", artistOf("Bob Marley Radio"));
    }

    @Test
    public void aChannelOfAGenreHasNoArtist() {
        assertNull(StationArtistIdentity.Registry.find("", "", "Classic Rock Radio"));
        assertNull(StationArtistIdentity.Registry.find("", "", "Classic Vinyl"));
        assertNull(StationArtistIdentity.Registry.find("", "", "Radio Paradise"));
        assertNull(StationArtistIdentity.Registry.find("", "", "SiriusXM Hits 1"));
    }

    @Test
    public void aBandThatIsNotAChannelHasNoArtist() {
        // The name of the band is not the name of a station.
        assertNull(StationArtistIdentity.Registry.find("", "", "Radiohead"));
        assertNull(StationArtistIdentity.Registry.find("", "", "The 1975"));
    }

    @Test
    public void anEmptyNameHasNoArtist() {
        assertNull(StationArtistIdentity.Registry.find("", "", ""));
        assertNull(StationArtistIdentity.Registry.find("", "", null));
        assertNull(StationArtistIdentity.Registry.find(null, null, null));
    }

    @Test
    public void theActIsReadFromTheNameOfTheStation() {
        assertEquals("Pearl Jam", StationArtistIdentity.Registry.actNameOf("Pearl Jam Radio"));
        assertEquals("Phish", StationArtistIdentity.Registry.actNameOf("Phish Radio HD"));
        assertEquals("The Beatles", StationArtistIdentity.Registry.actNameOf("The Beatles Channel"));
        assertEquals("Classic Rock", StationArtistIdentity.Registry.actNameOf("Classic Rock Radio"));
        assertNull(StationArtistIdentity.Registry.actNameOf("Radio"));
        assertNull(StationArtistIdentity.Registry.actNameOf(""));
        assertNull(StationArtistIdentity.Registry.actNameOf(null));
    }

    @Test
    public void theListKnowsTheActsOfItsChannels() {
        assertTrue(StationArtistIdentity.Registry.isKnownArtist("Pearl Jam"));
        assertTrue(StationArtistIdentity.Registry.isKnownArtist("pearl jam"));
        assertTrue(StationArtistIdentity.Registry.isKnownArtist("Armin van Buuren"));
        assertFalse(StationArtistIdentity.Registry.isKnownArtist("Classic Rock"));
        assertFalse(StationArtistIdentity.Registry.isKnownArtist("Radiohead"));
        assertFalse(StationArtistIdentity.Registry.isKnownArtist(""));
        assertFalse(StationArtistIdentity.Registry.isKnownArtist(null));
    }

    @Test
    public void everyChannelHasItsData() {
        for (StationArtistIdentity identity : StationArtistIdentity.Registry.all()) {
            assertFalse(identity.getChannelId().isEmpty(),
                    "the channel " + identity.getChannelName() + " has no identifier");
            assertFalse(identity.getChannelNumber().isEmpty(),
                    "the channel " + identity.getChannelName() + " has no number");
            assertFalse(identity.getChannelName().isEmpty(),
                    "the channel " + identity.getChannelId() + " has no name");
            assertFalse(identity.getArtist().isEmpty(),
                    "the channel " + identity.getChannelName() + " has no act");
        }
    }

    @Test
    public void everyChannelIsOnlyInTheListOnce() {
        Set<String> ids = new HashSet<>();
        Set<String> numbers = new HashSet<>();
        for (StationArtistIdentity identity : StationArtistIdentity.Registry.all()) {
            assertTrue(ids.add(identity.getChannelId()),
                    "the channel " + identity.getChannelName() + " is in the list twice");
            assertTrue(numbers.add(identity.getChannelNumber()),
                    "the number " + identity.getChannelNumber() + " is in the list twice");
        }
    }

    @Test
    public void theListHoldsEveryChannelOfTheReference() {
        List<String> names = new ArrayList<>();
        for (StationArtistIdentity identity : StationArtistIdentity.Registry.all()) {
            names.add(identity.getChannelName());
        }

        assertEquals(23, names.size());
        assertTrue(names.containsAll(Arrays.asList(
                "Life with John Mayer", "The Kelly Clarkson Connection", "The Beatles Channel",
                "Bob Marley's Tuff Gong", "E Street Radio", "Pearl Jam Radio", "Grateful Dead",
                "Radio Margaritaville", "Phish Radio", "Dave Matthews Band Radio", "Tom Petty Radio",
                "U2 X-Radio", "Ozzy's Boneyard", "Maximum Metallica", "Rock The Bells Radio",
                "Shade 45", "Talking Heads Radio", "Petty's Buried Treasure",
                "Steve Aoki's Remix Radio", "A State of Armin", "Experts Only Radio",
                "One World Radio", "The Tragically Hip Radio")));
    }

    private static void assertChannel(String number, String name, String artist) {
        StationArtistIdentity identity = StationArtistIdentity.Registry.find("", number, "");
        assertNotNull(identity, "the channel " + number + " is not in the list");
        assertEquals(name, identity.getChannelName());
        assertEquals(artist, identity.getArtist());

        StationArtistIdentity byName = StationArtistIdentity.Registry.find("", "", name);
        assertNotNull(byName, "the name " + name + " is not in the list");
        assertEquals(artist, byName.getArtist());
    }

    private static String artistOf(String stationName) {
        StationArtistIdentity identity =
                StationArtistIdentity.Registry.find("", "", stationName);
        assertNotNull(identity, "the station " + stationName + " has no act");
        return identity.getArtist();
    }
}
