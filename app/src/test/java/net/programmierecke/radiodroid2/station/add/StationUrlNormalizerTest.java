package net.programmierecke.radiodroid2.station.add;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules that make the address that the user wrote into an address that
 * the app may ask.
 */
class StationUrlNormalizerTest {

    @Test void anAddressWithoutASchemeIsGivenTheSchemeOfTheWeb() {
        assertEquals("https://example.org/stream", StationUrlNormalizer.normalize("example.org/stream"));
        assertEquals("https://example.org", StationUrlNormalizer.normalize("example.org"));
        assertEquals("https://example.org:8000/stream", StationUrlNormalizer.normalize("example.org:8000/stream"));
    }

    @Test void anAddressThatNamesTheSchemeKeepsIt() {
        assertEquals("http://example.org/stream", StationUrlNormalizer.normalize("http://example.org/stream"));
        assertEquals("https://example.org/stream", StationUrlNormalizer.normalize("https://example.org/stream"));
        assertEquals("rtsp://example.org/stream", StationUrlNormalizer.normalize("rtsp://example.org/stream"));
    }

    @Test void theSpacesAroundAnAddressAreNotPartOfIt() {
        assertEquals("https://example.org/stream", StationUrlNormalizer.normalize("  https://example.org/stream  "));
        assertEquals("https://example.org/stream", StationUrlNormalizer.normalize("example.org /stream"));
    }

    @Test void nothingIsNoAddress() {
        assertEquals("", StationUrlNormalizer.normalize(null));
        assertEquals("", StationUrlNormalizer.normalize(""));
        assertEquals("", StationUrlNormalizer.normalize("   "));
    }

    @Test void anAddressThatNamesAnotherSchemeIsGivenUp() {
        // The app cannot play these, so it must not pretend that it can.
        assertEquals("", StationUrlNormalizer.normalize("mailto:someone@example.org"));
        assertEquals("", StationUrlNormalizer.normalize("file:///etc/passwd"));
        assertEquals("", StationUrlNormalizer.normalize("javascript:alert(1)"));
        assertEquals("", StationUrlNormalizer.normalize("data:text/plain,hello"));
    }

    @Test void anAddressThatStartsWithTwoSlashesIsMadeWhole() {
        assertEquals("https://example.org/stream", StationUrlNormalizer.normalize("//example.org/stream"));
    }

    @Test void theNameOfTheHostIsReadWithoutTheSchemeAndThePort() {
        assertEquals("example.org", StationUrlNormalizer.hostOf("https://example.org/stream"));
        assertEquals("example.org", StationUrlNormalizer.hostOf("http://example.org:8000/stream"));
        assertEquals("example.org", StationUrlNormalizer.hostOf("example.org/stream"));
        assertEquals("example.org", StationUrlNormalizer.hostOf("https://user@example.org/stream"));
        assertEquals("", StationUrlNormalizer.hostOf(null));
    }

    @Test void theWordsOfTheNameOfAStationAreFreeOfTheNoise() {
        // The parts that every address of the world has in front of it say
        // nothing about the name of the station.
        assertEquals("classic fm", StationUrlNormalizer.nameKeywordsOf("https://www.classic-fm.org/stream"));
        assertEquals("bbc radio 1", StationUrlNormalizer.nameKeywordsOf("https://stream.bbc-radio-1.co.uk/stream"));
        // The name of the country says nothing about the name of the
        // station, and the directory finds nothing when it is asked for a
        // word that is not in the name.
        assertEquals("fip", StationUrlNormalizer.nameKeywordsOf("https://icecast.radiofrance.fr/fip-midfi.mp3"));
    }

    @Test void aHostInsideTheNetworkHasNoWordsForTheDirectory() {
        // The directory of the radio browser knows nothing about a name
        // inside the network of the user.
        assertEquals("", StationUrlNormalizer.nameKeywordsOf("https://localhost/stream"));
        assertEquals("", StationUrlNormalizer.nameKeywordsOf("https://radio/stream"));
    }
}
