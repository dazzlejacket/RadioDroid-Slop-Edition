package net.programmierecke.radiodroid2.discovery.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationDiscoveryCatalogTest {

    @Test
    void youRadioParsesExclusiveAndMusicVaultStations() {
        String vaultJson = "{\"name\":\"Music Vault\",\"slug\":\"music-vault\",\"stations\":["
                + "{\"id\":818,\"name\":\"1985\",\"slug\":\"ticktock-1985\",\"live\":true,"
                + "\"stream_url\":\"https://live.mystreaming.net/tt/1985/icecast.audio\","
                + "\"logo\":\"abc.png\",\"brand\":{\"name\":\"Tick Tock Radio\"},"
                + "\"description\":\"<p>Hits from 1985</p>\"}"
                + "]}";
        List<CatalogStation> vault = YouRadioCatalogProvider.parseStylePayload(
                vaultJson, YouRadioCatalogProvider.COLLECTION_MUSIC_VAULT, "YouRadio Music Vault", true);
        assertEquals(1, vault.size());
        assertEquals("YouRadio Music Vault 1985", vault.get(0).name);
        assertEquals("https://live.mystreaming.net/tt/1985/icecast.audio", vault.get(0).streamUrl);
        assertEquals("https://manager.uber.radio/static/uploads/station/abc.png", vault.get(0).iconUrl);
        assertTrue(vault.get(0).decade.contains("1985"));
        assertTrue(vault.get(0).decade.contains("1980s"));

        String exclusiveJson = "{\"name\":\"All Stations\",\"slug\":\"all-stations\",\"stations\":["
                + "{\"id\":1,\"name\":\"The Beatles\",\"slug\":\"exclusiveradio-beatles\",\"live\":true,"
                + "\"stream_url\":\"https://streaming.exclusive.radio/er/beatles/icecast.audio\","
                + "\"logo\":\"beatles.png\",\"brand\":{\"name\":\"Exclusively\"}}"
                + "]}";
        List<CatalogStation> exc = YouRadioCatalogProvider.parseStylePayload(
                exclusiveJson, YouRadioCatalogProvider.COLLECTION_EXCLUSIVE, "YouRadio / Exclusive Radio", false);
        assertEquals(1, exc.size());
        assertEquals("The Beatles", exc.get(0).artist);
        assertTrue(exc.get(0).name.contains("The Beatles"));
    }

    @Test
    void radioBobParsesOfficialLivestreamPageAndPrefersMp3192() {
        String html = "<li class=\"element element-panels-accordion\">"
                + "<a href=\"#\" class=\"uk-accordion-title\">  AC/DC  </a>"
                + "<div class=\"uk-accordion-content\"><p>"
                + "MP3: <a href=\"http://streams.radiobob.de/bob-acdc/mp3-192/mediaplayer\">mp3</a>"
                + "Mobile: <a href=\"http://streams.radiobob.de/bob-acdc/aac-64/mediaplayer\">aac</a>"
                + "</p></div></li>"
                + "<li class=\"element element-panels-accordion\">"
                + "<a href=\"#\" class=\"uk-accordion-title\">80er Rock</a>"
                + "<div class=\"uk-accordion-content\"><p>"
                + "MP3: <a href=\"http://streams.radiobob.de/bob-80srock/mp3-192/mediaplayer\">mp3</a>"
                + "</p></div></li>";

        List<CatalogStation> stations = RadioBobCatalogProvider.parseLivestreamHtml(html);
        assertEquals(2, stations.size());
        assertEquals("RADIO BOB! AC/DC", stations.get(0).name);
        assertEquals("https://streams.radiobob.de/bob-acdc/mp3-192/mediaplayer", stations.get(0).streamUrl);
        assertEquals(192, stations.get(0).bitrate);
        assertEquals("AC/DC", stations.get(0).artist);
        assertEquals("1980s", stations.get(1).decade);
    }

    @Test
    void miledMusicParsesStationsAndCoverArt() {
        String html = "<div class=\"gdlr-item gdlr-album-item\">"
                + "<div class=\"gdlr-album-image\"><a href=\"https://miledmusic.com/album/80s/\">"
                + "<img src=\"https://miledmusic.com/wp-content/uploads/80s.jpg\" /></a></div>"
                + "<ol class=\"gdlr-album-list\">"
                + "<li data-mp3=\"https://miledmusic1-cybertec.radioca.st/stream\">Miled Music 80\u2019s // <span></span></li>"
                + "</ol></div></div></div>";
        List<CatalogStation> stations = MiledMusicCatalogProvider.parseHomepageHtml(html);
        assertEquals(1, stations.size());
        assertEquals("Miled Music 80\u2019s", stations.get(0).name);
        assertEquals("https://miledmusic1-cybertec.radioca.st/stream", stations.get(0).streamUrl);
        assertEquals("https://miledmusic.com/wp-content/uploads/80s.jpg", stations.get(0).iconUrl);
        assertEquals("1980s", stations.get(0).decade);
        assertEquals("MX", stations.get(0).countryCode);
    }

    @Test
    void openNetworkProvidersParseSomaFmRadioParadiseNtsAndLautFm() {
        String soma = "{\"channels\":[{\"id\":\"groovesalad\",\"title\":\"Groove Salad\","
                + "\"genre\":\"ambient|electronic\",\"largeimage\":\"https://api.somafm.com/logos/256/gs.png\","
                + "\"description\":\"Chill beats\"}]}";
        assertEquals(1, SomaFmCatalogProvider.parseChannelsJson(soma).size());

        String rp = "[{\"chan\":\"0\",\"title\":\"The Main Mix\",\"slug\":\"main-mix\"}]";
        List<CatalogStation> rpStations = RadioParadiseCatalogProvider.parseChannelListJson(rp);
        assertEquals(2, rpStations.size());
        assertEquals("FLAC", rpStations.get(0).codec);

        String nts = "{\"results\":[{\"mixtape_alias\":\"slow-focus\",\"title\":\"Slow Focus\","
                + "\"audio_stream_endpoint\":\"https://stream-mixtape-geo.ntslive.net/mixtape\","
                + "\"subtitle\":\"Ambient\"}]}";
        // 2 live channels + 1 mixtape
        assertEquals(3, NtsRadioCatalogProvider.parseMixtapesJson(nts).size());

        String laut = "{\"results\":[{\"items\":[{\"station\":{\"name\":\"80s\","
                + "\"display_name\":\"80s Hits\",\"genres\":[\"80er\",\"Pop\"]}}]}]}";
        List<CatalogStation> lautStations = LautFmCatalogProvider.parseSearchJson(laut);
        assertEquals(1, lautStations.size());
        assertEquals("https://stream.laut.fm/80s", lautStations.get(0).streamUrl);
    }

    @Test
    void deduplicatorRemovesSchemeAndTrailingSlashDuplicatesAndEnrichesMetadata() {
        CatalogStation lowQuality = new CatalogStation("1", "youradio", "youradio", "YouRadio",
                "c", "YouRadio", "Exclusively Beatles", "http://streaming.exclusive.radio/er/beatles/icecast.audio/",
                "", "", "Beatles", "", "", "GB", "GB", "english", "MP3", 64, false, "");
        CatalogStation highQuality = new CatalogStation("2", "youradio", "youradio", "YouRadio",
                "c", "YouRadio", "Exclusively Beatles", "https://streaming.exclusive.radio/er/beatles/icecast.audio",
                "https://you.radio/station/exclusiveradio-beatles", "https://logo.example/beatles.png",
                "The Beatles", "", "beatles,rock", "United Kingdom", "GB", "english", "MP3", 128, false, "");

        CatalogDeduplicator.DedupeResult<CatalogStation> res =
                CatalogDeduplicator.deduplicateCatalog(Arrays.asList(lowQuality, highQuality));
        assertEquals(1, res.items.size());
        assertEquals(1, res.duplicatesRemoved);
        assertEquals("https://logo.example/beatles.png", res.items.get(0).iconUrl);
    }

    @Test
    void searchQueryMatchesArtistDecadeYearGenreNetworkAndCountry() {
        CatalogStation vault1985 = new CatalogStation("v85", "youradio", "youradio", "YouRadio",
                "youradio-music-vault", "YouRadio Music Vault", "YouRadio Music Vault 1985",
                "https://live.mystreaming.net/tt/1985/icecast.audio", "", "", "", "1985,1980s",
                "youradio,music vault,1985,1980s", "United Kingdom", "GB", "english", "MP3", 128, false, "");
        CatalogStation bobAcdc = new CatalogStation("bob1", "radiobob", "radiobob", "RADIO BOB!",
                "radiobob-all", "RADIO BOB!", "RADIO BOB! AC/DC",
                "https://streams.radiobob.de/bob-acdc/mp3-192/mediaplayer", "", "", "AC/DC", "",
                "radio bob,rock,ac/dc", "Germany", "DE", "german", "MP3", 192, false, "");

        assertTrue(CatalogSearchQuery.freeText("80s", 10).matchScore(vault1985) > 0);
        assertTrue(CatalogSearchQuery.freeText("1985", 10).matchScore(vault1985) > 0);
        assertEquals(0, CatalogSearchQuery.freeText("1985", 10).matchScore(bobAcdc));
        assertTrue(new CatalogSearchQuery("", "AC/DC", "RADIO BOB", "rock", "", "DE", 10)
                .matchScore(bobAcdc) > 0);
        assertEquals(0, CatalogSearchQuery.byCountry("US", 10).matchScore(bobAcdc));
    }

    @Test
    void cacheStoreRoundTripsAndManagerDegradesGracefullyWhenProviderFails(@TempDir File tempDir) {
        CatalogCacheStore store = new CatalogCacheStore(tempDir);
        CatalogStation sample = new CatalogStation("id1", "good", "good", "GoodNet",
                "col1", "GoodNet", "Good Station", "https://good.example/stream.mp3",
                "", "", "", "1990s", "rock", "US", "US", "english", "MP3", 128, false, "");
        assertTrue(store.write("good", 1_000_000L, Collections.singletonList(sample)));

        CatalogCacheStore.CachedCatalog read = store.read("good");
        assertNotNull(read);
        assertEquals(1, read.stations.size());
        assertTrue(read.isFresh(1_000_500L, 60_000L));
        assertFalse(read.isFresh(2_000_000L, 60_000L));

        StationCatalogProvider failingProvider = new StationCatalogProvider() {
            @Override public String getId() { return "broken"; }
            @Override public String getDisplayName() { return "Broken"; }
            @Override public String getHomepageUrl() { return "https://broken.invalid"; }
            @Override public List<CatalogStation> fetchCatalog(OkHttpClient httpClient) throws IOException {
                throw new IOException("Simulated outage");
            }
            @Override public List<NetworkCollection> buildCollections(List<CatalogStation> stations) {
                return Collections.emptyList();
            }
        };
        StationCatalogProvider healthyProvider = new StationCatalogProvider() {
            @Override public String getId() { return "good"; }
            @Override public String getDisplayName() { return "GoodNet"; }
            @Override public String getHomepageUrl() { return "https://good.example"; }
            @Override public List<CatalogStation> fetchCatalog(OkHttpClient httpClient) {
                return Collections.singletonList(sample);
            }
            @Override public List<NetworkCollection> buildCollections(List<CatalogStation> stations) {
                return Collections.singletonList(new NetworkCollection(
                        "col1", "good", "GoodNet", "desc", "https://good.example", "", "US", stations));
            }
        };

        StationCatalogManager manager = new StationCatalogManager(
                Arrays.asList(failingProvider, healthyProvider), store, CatalogCacheStore.DEFAULT_TTL_MS);
        StationCatalogManager.CatalogReport report = manager.loadAll(new OkHttpClient(), true);
        assertEquals(1, report.allStations.size());
        assertEquals(1, report.collections.size());
        assertFalse(report.providers.get(0).healthy);
        assertTrue(report.providers.get(1).healthy);
    }
}
