package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks the rules of the enrichment of the radio browser.
 */
public class RadioBrowserEnricherTest {

    /**
     * A radio browser that answers from a table that the test writes.
     */
    private static final class FakeLookup implements RadioBrowserEnricher.Lookup {

        final List<String> askedUrls = new ArrayList<>();
        final List<String> askedNames = new ArrayList<>();

        RadioBrowserEnricher.Entry byUrl;
        RadioBrowserEnricher.Entry byName;

        @Nullable
        @Override
        public RadioBrowserEnricher.Entry findByUrl(@NonNull String streamUrl) {
            askedUrls.add(streamUrl);
            return byUrl;
        }

        @Nullable
        @Override
        public RadioBrowserEnricher.Entry findByName(@NonNull String name, @NonNull String country) {
            askedNames.add(name);
            return byName;
        }
    }

    private static ImportStation station(String name, String url) {
        ImportStation station = new ImportStation();
        station.name = name;
        station.streamUrl = url;
        return station;
    }

    private static RadioBrowserEnricher.Entry entry(String uuid, String name) {
        return new RadioBrowserEnricher.Entry(uuid, name, "https://example.org/stream",
                "https://example.org/logo.png", "Germany", "german", "pop,rock", 128, "MP3", false);
    }

    @Test
    public void theWordsOfTheRadioBrowserFillTheGaps() {
        ImportStation station = station("Some Radio", "https://example.org/stream");
        station.country = "";
        station.language = "";
        station.tags = "";
        station.logoUrl = "";
        station.codec = "";
        station.bitrate = 0;

        FakeLookup lookup = new FakeLookup();
        lookup.byUrl = entry("uuid-1", "Some Radio");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, lookup);

        assertEquals(1, result.enriched);
        assertEquals("uuid-1", station.radioBrowserUuid);
        assertEquals("Germany", station.country);
        assertEquals("german", station.language);
        assertEquals("pop,rock", station.tags);
        assertEquals("https://example.org/logo.png", station.logoUrl);
        assertEquals("MP3", station.codec);
        assertEquals(128, station.bitrate);
    }

    @Test
    public void thePlaylistWinsOverTheRadioBrowser() {
        ImportStation station = station("Some Radio", "https://example.org/stream");
        station.country = "France";
        station.language = "french";
        station.tags = "jazz";
        station.logoUrl = "https://mine.org/logo.png";
        station.codec = "AAC";
        station.bitrate = 320;

        FakeLookup lookup = new FakeLookup();
        lookup.byUrl = entry("uuid-1", "Some Radio");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertEquals("France", station.country);
        assertEquals("french", station.language);
        assertEquals("jazz", station.tags);
        assertEquals("https://mine.org/logo.png", station.logoUrl);
        assertEquals("AAC", station.codec);
        assertEquals(320, station.bitrate);
    }

    @Test
    public void theStationIsLookedForByItsAddressFirst() {
        ImportStation station = station("Some Radio", "https://example.org/stream");

        FakeLookup lookup = new FakeLookup();
        lookup.byUrl = entry("uuid-1", "Some Radio");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertEquals(1, lookup.askedUrls.size());
        assertEquals("https://example.org/stream", lookup.askedUrls.get(0));
        assertTrue(lookup.askedNames.isEmpty());
    }

    @Test
    public void theStationIsLookedForByItsNameWhenTheAddressIsUnknown() {
        ImportStation station = station("Some Radio", "https://example.org/stream");

        FakeLookup lookup = new FakeLookup();
        lookup.byName = entry("uuid-2", "Some Radio");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertEquals(1, lookup.askedUrls.size());
        assertEquals(1, lookup.askedNames.size());
        assertEquals("Some Radio", lookup.askedNames.get(0));
        assertEquals("uuid-2", station.radioBrowserUuid);
    }

    @Test
    public void aStationThatThePlaylistKnowsIsNotLookedFor() {
        ImportStation station = station("Some Radio", "https://example.org/stream");
        station.radioBrowserUuid = "uuid-known";

        FakeLookup lookup = new FakeLookup();

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);
        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, lookup);

        assertTrue(lookup.askedUrls.isEmpty());
        assertTrue(lookup.askedNames.isEmpty());
        assertEquals(0, result.enriched);
        assertEquals("uuid-known", station.radioBrowserUuid);
    }

    @Test
    public void theSameAddressIsADuplicate() {
        ImportStation first = station("Radio One", "https://example.org/stream");
        ImportStation second = station("Radio Two", "https://example.org/stream");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(first);
        stations.add(second);

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, new FakeLookup());

        assertEquals(1, result.duplicates.size());
        RadioBrowserEnricher.Duplicate duplicate = result.duplicates.get(0);
        assertEquals("Radio Two", duplicate.stationName);
        assertEquals("Radio One", duplicate.otherStationName);
        assertEquals(RadioBrowserEnricher.DuplicateReason.SAME_ADDRESS, duplicate.reason);
    }

    @Test
    public void theSameStationUnderTwoAddressesIsADuplicate() {
        ImportStation first = station("Radio One", "https://example.org/one");
        ImportStation second = station("Radio One", "https://example.org/two");
        first.radioBrowserUuid = "uuid-same";
        second.radioBrowserUuid = "uuid-same";

        List<ImportStation> stations = new ArrayList<>();
        stations.add(first);
        stations.add(second);

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, new FakeLookup());

        assertEquals(1, result.duplicates.size());
        assertEquals(RadioBrowserEnricher.DuplicateReason.SAME_STATION,
                result.duplicates.get(0).reason);
    }

    @Test
    public void differentStationsAreNoDuplicates() {
        ImportStation first = station("Radio One", "https://example.org/one");
        ImportStation second = station("Radio Two", "https://example.org/two");

        List<ImportStation> stations = new ArrayList<>();
        stations.add(first);
        stations.add(second);

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, new FakeLookup());

        assertTrue(result.duplicates.isEmpty());
    }

    @Test
    public void aStationThatCanNotBePlayedIsNotLookedFor() {
        ImportStation station = station("No Address", "");

        FakeLookup lookup = new FakeLookup();

        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertTrue(lookup.askedUrls.isEmpty());
        assertTrue(lookup.askedNames.isEmpty());
    }

    @Test
    public void aBigPlaylistIsNotAskedForEveryStation() {
        List<ImportStation> stations = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            stations.add(station("Radio " + i, "https://example.org/" + i));
        }

        FakeLookup lookup = new FakeLookup();

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, lookup, 4);

        // Every station that is asked for by its address and by its name
        // costs one question, so four questions reach four stations.
        assertEquals(4, lookup.askedUrls.size() + lookup.askedNames.size());
        assertTrue(result.incomplete);
    }

    @Test
    public void aStationThatIsFoundByItsAddressCostsOneQuestion() {
        List<ImportStation> stations = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            stations.add(station("Radio " + i, "https://example.org/" + i));
        }

        FakeLookup lookup = new FakeLookup();
        lookup.byUrl = entry("uuid-1", "Radio");

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, lookup, 4);

        // Every station is found by its address, so every station costs one
        // question and the budget of four reaches four stations.
        assertEquals(4, lookup.askedUrls.size());
        assertTrue(lookup.askedNames.isEmpty());
        assertEquals(4, result.enriched);
    }

    @Test
    public void theMarkOfAnHlsStreamIsOnlyTakenOverFromAnExactMatch() {
        ImportStation byAddress = station("Radio", "https://example.org/stream");
        RadioBrowserEnricher.Entry hls = new RadioBrowserEnricher.Entry("uuid", "Radio",
                "https://example.org/stream", "", "", "", "", 0, "", true);

        FakeLookup lookup = new FakeLookup();
        lookup.byUrl = hls;

        List<ImportStation> stations = new ArrayList<>();
        stations.add(byAddress);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertTrue(byAddress.hls);
    }

    @Test
    public void aStationThatIsFoundByItsNameKeepsItsOwnForm() {
        ImportStation byName = station("Radio", "https://example.org/stream");
        RadioBrowserEnricher.Entry hls = new RadioBrowserEnricher.Entry("uuid", "Radio",
                "https://example.org/other", "", "", "", "", 0, "", true);

        FakeLookup lookup = new FakeLookup();
        lookup.byName = hls;

        List<ImportStation> stations = new ArrayList<>();
        stations.add(byName);
        RadioBrowserEnricher.enrich(stations, lookup);

        assertFalse(byName.hls);
        assertEquals("uuid", byName.radioBrowserUuid);
    }

    @Test
    public void theResultHoldsTheStationsThatWereGiven() {
        ImportStation station = station("Radio", "https://example.org/stream");
        List<ImportStation> stations = new ArrayList<>();
        stations.add(station);

        RadioBrowserEnricher.Result result = RadioBrowserEnricher.enrich(stations, new FakeLookup());

        assertNotNull(result.stations);
        assertEquals(1, result.stations.size());
        assertTrue(result.duplicates.isEmpty());
        assertFalse(result.incomplete);
    }
}
