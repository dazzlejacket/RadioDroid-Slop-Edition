package net.programmierecke.radiodroid2.station.curated;

import static org.junit.jupiter.api.Assertions.*;

import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import okhttp3.HttpUrl;

class CuratedStationsCatalogTest {

    @Test
    void bundledCuratedCatalogContainsMelodiaAllRadioParadiseAndAllSomaFmWithMetadata() throws Exception {
        String curatedJson = new String(
                Files.readAllBytes(Paths.get("src/main/assets/curated_stations.json")),
                StandardCharsets.UTF_8);
        String registryJson = new String(
                Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")),
                StandardCharsets.UTF_8);

        CuratedStationsCatalog catalog = CuratedStationsCatalog.parse(curatedJson);
        DiscoveryRegistry registry = new DiscoveryRegistry(registryJson);

        assertEquals(1, catalog.version);
        assertTrue(catalog.stations.size() >= 65, "Expected Melodia + Radio Paradise + SomaFM");

        Set<String> uuids = new HashSet<>();
        boolean hasMelodia = false;
        int rpFlac = 0;
        int rpAac128 = 0;
        int somafm = 0;

        for (DataRadioStation station : catalog.stations) {
            assertFalse(station.StationUuid.isEmpty());
            assertTrue(uuids.add(station.StationUuid), "Duplicate UUID: " + station.Name);
            assertTrue(station.isImported(), "Curated stations must be imported for Search/Imported");
            assertTrue(station.StreamUrl.startsWith("https://"));

            // Every curated station must match an exact entry in metadata_sources.json
            DiscoveryRegistry.Entry meta = registry.find(HttpUrl.get(station.StreamUrl), "");
            assertNotNull(meta, "Missing metadata_sources.json entry for " + station.Name
                    + " (" + station.StreamUrl + ")");

            if (station.StreamUrl.contains("master.letio.com/io/?gs=7000")) {
                hasMelodia = true;
                assertTrue(station.Hls);
            } else if (station.StreamUrl.contains("stream.radioparadise.com/")) {
                if ("FLAC".equals(station.Codec)) {
                    rpFlac++;
                    if (station.Name.contains("Serenity")) {
                        assertTrue(station.StreamUrl.endsWith("/serenity-flac"),
                                "Serenity has no published FLAC+metadata endpoint");
                    } else {
                        assertTrue(station.StreamUrl.endsWith("flacm"),
                                "Bundled Radio Paradise FLAC streams must use the metadata endpoint: "
                                        + station.Name);
                    }
                }
                if ("AAC".equals(station.Codec) && station.Bitrate == 128) rpAac128++;
            } else if (station.StreamUrl.contains("somafm.com/")) {
                somafm++;
            }
        }

        assertTrue(hasMelodia, "Melodia Stereo 730 AM must be bundled");
        assertEquals(9, rpFlac, "All 9 Radio Paradise mixes must have FLAC");
        assertEquals(8, rpAac128, "All 8 Radio Paradise AAC mixes must have 128k AAC");
        assertTrue(somafm >= 45, "All official SomaFM channels must be bundled");
    }
}
