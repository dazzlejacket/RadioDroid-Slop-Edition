package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The decision what has to be done with a station of a playlist.
 *
 * <p>The decision is what keeps an import from making a station twice and
 * from throwing the arrangement of the user away.</p>
 */
class ImportDecisionTest {

    private static ImportStation station(String name, String streamUrl) {
        ImportStation station = new ImportStation();
        station.name = name;
        station.streamUrl = streamUrl;
        station.ensureUuid();
        return station;
    }

    private static ImportDecision.Existing existingOf(ImportStation station) {
        return new ImportDecision.Existing(station.getDisplayName(), station.streamUrl,
                station.logoUrl, station.group, station.tags, station.language, station.codec,
                station.bitrate, station.hls, station.xmPlaylistChannelId, station.xtreamStreamId);
    }

    @Test
    void aStationThatTheDatabaseDoesNotKnowIsNew() {
        ImportStation station = station("Sirius One", "http://example.com/one");

        ImportDecision decision = ImportDecision.decide(station, null);

        assertEquals(ImportDecision.Outcome.NEW, decision.outcome);
    }

    @Test
    void aStationThatTheDatabaseKnowsAndThatIsTheSameIsUnchanged() {
        ImportStation station = station("Sirius One", "http://example.com/one");

        ImportDecision decision = ImportDecision.decide(station, existingOf(station));

        assertEquals(ImportDecision.Outcome.UNCHANGED, decision.outcome);
    }

    @Test
    void aStationWithANewNameIsChanged() {
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = existingOf(station);

        station.name = "Sirius One (SiriusXM)";

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UPDATED, decision.outcome);
    }

    @Test
    void aStationWithANewGroupIsChanged() {
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = existingOf(station);

        station.group = "SiriusXM";

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UPDATED, decision.outcome);
    }

    @Test
    void aStationWithANewChannelIdIsChanged() {
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = existingOf(station);

        station.xmPlaylistChannelId = "sxm.siriusone";

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UPDATED, decision.outcome);
    }

    @Test
    void theAddressIsTheSameWithoutSpacesAndCase() {
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = new ImportDecision.Existing(
                station.getDisplayName(), "HTTP://Example.com/One", station.logoUrl, station.group,
                station.tags, station.language, station.codec, station.bitrate, station.hls,
                station.xmPlaylistChannelId, station.xtreamStreamId);

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UNCHANGED, decision.outcome);
    }

    @Test
    void aStationWithANewCountryIsChanged() {
        // The country that the radio browser gave must reach the station of
        // the database, even when nothing else of the station changed.
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = existingOf(station);

        station.country = "Germany";

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UPDATED, decision.outcome);
    }

    @Test
    void aStationWithoutACountryKeepsTheCountryOfTheDatabase() {
        ImportStation station = station("Sirius One", "http://example.com/one");
        ImportDecision.Existing existing = new ImportDecision.Existing(
                station.getDisplayName(), station.streamUrl, station.logoUrl, station.group,
                station.tags, station.language, station.codec, station.bitrate, station.hls,
                station.xmPlaylistChannelId, station.xtreamStreamId, null, "Germany");

        ImportDecision decision = ImportDecision.decide(station, existing);

        assertEquals(ImportDecision.Outcome.UNCHANGED, decision.outcome);
    }

    @Test
    void aStationWithoutAnAddressIsSkipped() {
        ImportStation station = station("Nothing", "");
        ImportDecision decision = ImportDecision.decide(station, null);

        assertEquals(ImportDecision.Outcome.SKIPPED, decision.outcome);
    }

    @Test
    void aStationWithAnAddressThatTheAppCanNotOpenIsSkipped() {
        ImportStation station = station("Nothing", "ftp://example.com/one");

        ImportDecision decision = ImportDecision.decide(station, null);

        assertEquals(ImportDecision.Outcome.SKIPPED, decision.outcome);
    }

    @Test
    void aStationWithAnAddressThatTheAppCanOpenIsUsed() {
        ImportStation station = station("Something", "http://example.com/one");

        ImportDecision decision = ImportDecision.decide(station, null);

        assertEquals(ImportDecision.Outcome.NEW, decision.outcome);
    }
}
