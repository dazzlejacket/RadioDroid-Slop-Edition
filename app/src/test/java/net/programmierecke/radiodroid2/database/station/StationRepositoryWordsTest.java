package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The rule that a playlist which knows nothing about a word of a station must
 * not wipe that word out of the database.
 *
 * <p>The words of the radio browser and the arrangement of the user would be
 * lost at every import otherwise.</p>
 */
class StationRepositoryWordsTest {

    @Test void theWordOfThePlaylistWins() {
        assertEquals("Germany", StationRepository.keepWhenEmpty("Germany", "Spain"));
        assertEquals("pop", StationRepository.keepWhenEmpty("pop", "rock"));
    }

    @Test void anEmptyWordOfThePlaylistKeepsTheWordOfTheDatabase() {
        assertEquals("Spain", StationRepository.keepWhenEmpty("", "Spain"));
        assertEquals("Spain", StationRepository.keepWhenEmpty("   ", "Spain"));
        assertEquals("Spain", StationRepository.keepWhenEmpty(null, "Spain"));
    }

    @Test void anEmptyWordOfTheDatabaseStaysEmpty() {
        assertEquals("", StationRepository.keepWhenEmpty("", ""));
        assertEquals("", StationRepository.keepWhenEmpty(null, null));
        assertEquals("", StationRepository.keepWhenEmpty("  ", null));
    }
}
