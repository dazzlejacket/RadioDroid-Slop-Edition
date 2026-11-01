package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The search for the place that names the songs of a station, with a reader
 * that only knows the answers of the test. No network, no app state.
 */
class MetadataSourceResolverTest {

    /** A reader that answers from a table of addresses. */
    private static final class Fake implements MetadataSourceResolver.Fetcher {
        final Map<String, String> documents = new LinkedHashMap<>();
        final List<String> requested = new ArrayList<>();

        Fake put(String url, String type, String body) {
            documents.put(url, type + "\n" + body);
            return this;
        }

        @Override
        public MetadataSourceResolver.SourceDocument fetch(okhttp3.HttpUrl url) {
            String key = url.toString();
            requested.add(key);
            String answer = documents.get(key);
            if (answer == null) {
                return null;
            }
            int split = answer.indexOf('\n');
            return new MetadataSourceResolver.SourceDocument(url, answer.substring(0, split),
                    answer.substring(split + 1));
        }
    }

    private static StationFacts station(String stream, String home, String name) {
        return new StationFacts(okhttp3.HttpUrl.parse(stream),
                home == null ? null : okhttp3.HttpUrl.parse(home), name);
    }

    /**
     * The list of the songs of a station whose newest song started a minute
     * before the moment of the observation.
     */
    private static String freshList(long now) {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
        format.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return "{\"success\":true,\"data\":[{\"cancion\":\"SONG\",\"artista\":\"ARTIST\",\"fecha\":\""
                + format.format(new java.util.Date(now - 60_000L)) + "\"}]}";
    }

    @Test void platformOfTheStreamWinsOverTheSiteOfTheStation() {
        Fake fake = new Fake();
        java.text.SimpleDateFormat stamp = new java.text.SimpleDateFormat(
                "dd/MMM/yyyy:HH:mm:ss Z", java.util.Locale.US);
        fake.put("https://radio.example.org/status-json.xsl", "application/json",
                "{\"icestats\":{\"source\":{\"listenurl\":\"https://radio.example.org/live\","
                        + "\"title\":\"Artist - Song\",\"metadata_updated\":\""
                        + stamp.format(new java.util.Date()) + "\"}}}");
        fake.put("https://radio.example.org/", "text/html", "<html><body>nothing</body></html>");
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://radio.example.org/", "Radio Example"),
                null, "", null, fake, System.currentTimeMillis());
        assertTrue(resolution.isUsable());
        assertEquals("platform-mount", resolution.note);
        assertEquals(MetadataSourceTier.PLATFORM, resolution.winner.tier);
        assertEquals(MetadataIdentityProof.PLATFORM_MOUNT, resolution.winner.proof);
    }

    @Test void theSiteOfTheStationIsWalkedUntilTheListOfTheSongsIsFound() {
        Fake fake = new Fake();
        long now = System.currentTimeMillis();
        fake.put("https://station.example/", "text/html",
                "<a href=\"/playlist/\">playlist</a><script>const url = "
                        + "\"https:\\/\\/station.example\\/wp-admin\\/admin-ajax.php?action=get_radio_playlist\";</script>");
        fake.put("https://station.example/playlist/", "text/html",
                "<script>const url = \"https:\\/\\/station.example\\/wp-admin\\/admin-ajax.php"
                        + "?action=get_radio_playlist\";</script>");
        fake.put("https://station.example/wp-admin/admin-ajax.php?action=get_radio_playlist",
                "application/json", freshList(now));
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://station.example/", "Radio Example"),
                null, "", null, fake, now);
        assertTrue(resolution.isUsable(), "the list of the songs of the station must be found");
        assertEquals("station-site", resolution.note);
        assertEquals(MetadataSourceTier.STATION_API, resolution.winner.tier);
        assertEquals("SONG", resolution.track.title);
        assertEquals("ARTIST", resolution.track.artist);
        assertTrue(resolution.track.songStartMillis > 0, "the source named the start of the song");
    }

    @Test void aListThatIsOlderThanTheSongIsKeptAsAFallback() {
        // A list whose newest song is old is not the song that plays now.
        // The place is still kept, so that the site of the station is not
        // walked again for every song.
        Fake fake = new Fake();
        long now = System.currentTimeMillis();
        fake.put("https://station.example/", "text/html",
                "<a href=\"/playlist/\">playlist</a>");
        fake.put("https://station.example/playlist/", "application/json", freshList(now - 25 * 60_000L));
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://station.example/", "Radio Example"),
                null, "", null, fake, now);
        assertTrue(resolution.isUsable(), "the place of the list is found");
        assertEquals("station-site-outdated", resolution.note);
        assertFalse(resolution.track.fresh(now), "the song of an old list is not the song that plays now");
    }

    @Test void aSiteFullOfLinksOfTheWebsiteStillFindsItsListOfSongs() {
        // A page of a website carries many links that have nothing to do
        // with the songs of the station. The place that names the songs has
        // to be found anyway.
        Fake fake = new Fake();
        fake.put("https://station.example/", "text/html",
                "<html><head>"
                        + "<link rel=\"alternate\" type=\"application/ld+json\" href=\"https://station.example/application/ld+json\">"
                        + "<link rel=\"alternate\" type=\"application/rss+xml\" href=\"https://station.example/feed\">"
                        + "<link rel=\"https://api.w.org/\" href=\"https://api.w.org/\">"
                        + "<link rel=\"EditURI\" href=\"https://station.example/wp-json/\">"
                        + "<link rel=\"stylesheet\" href=\"https://station.example/wp-content/themes/x/style.css\">"
                        + "<script src=\"https://station.example/wp-includes/js/jquery.js\"></script>"
                        + "</head><body>"
                        + "<a href=\"https://station.example/programacion/\">programme</a>"
                        + "<a href=\"https://station.example/playlist/\">playlist</a>"
                        + "<a href=\"https://open.spotify.com/playlist/abcdef\">playlist on another host</a>"
                        + "</body></html>");
        fake.put("https://station.example/playlist/", "text/html",
                "<script>const url = \"https:\\/\\/station.example\\/wp-admin\\/admin-ajax.php"
                        + "?action=get_radio_playlist\";</script>");
        fake.put("https://station.example/wp-admin/admin-ajax.php?action=get_radio_playlist",
                "application/json", freshList(System.currentTimeMillis()));
        long now = System.currentTimeMillis();
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://station.example/", "Radio Example"),
                null, "", null, fake, now);
        assertTrue(resolution.isUsable(), "the list of the songs of the station must be found");
        assertEquals("station-site", resolution.note);
        assertEquals("SONG", resolution.track.title);
        assertFalse(fake.requested.contains("https://api.w.org/"),
                "the links of the website are not places of songs");
        assertFalse(fake.requested.contains("https://station.example/application/ld+json"),
                "the links of the website are not places of songs");
        assertFalse(fake.requested.contains("https://open.spotify.com/playlist/abcdef"),
                "the page of another host is not read");
    }

    @Test void aForeignPageIsNeverReadAndTheStreamDecidesTheProof() {
        Fake fake = new Fake();
        fake.put("https://station.example/", "text/html",
                "<a href=\"https://stranger.example/playlist\">songs</a>"
                        + "<a href=\"https://radio.example.org/live\">the stream</a>");
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://station.example/", "Radio Example"),
                null, "", null, fake, System.currentTimeMillis());
        assertFalse(resolution.isUsable());
        assertFalse(fake.requested.contains("https://stranger.example/playlist"),
                "the page of a stranger is not read");
    }

    @Test void theSourceOfTheUserIsUsedAndNeverOverruled() {
        Fake fake = new Fake();
        fake.put("https://radio.example.org/status-json.xsl", "application/json",
                "{\"icestats\":{\"source\":{\"listenurl\":\"https://radio.example.org/live\","
                        + "\"title\":\"Platform Song\"}}}");
        fake.put("https://chosen.example/now.json", "application/json",
                "{\"songs\":[{\"title\":\"Chosen Song\",\"artist\":\"Chosen Artist\"}]}");
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://radio.example.org/live", "https://station.example/", "Radio Example"),
                null, "https://chosen.example/now.json", null, fake, System.currentTimeMillis());
        assertTrue(resolution.isUsable());
        assertEquals("manual", resolution.note);
        assertEquals(MetadataSourceTier.MANUAL, resolution.winner.tier);
        assertEquals(MetadataIdentityProof.MANUAL, resolution.winner.proof);
        assertEquals("Chosen Song", resolution.track.title);
    }

    @Test void aThirdPartySourceOnlyEverHints() {
        Fake fake = new Fake();
        fake.put("https://station.example/", "text/html", "<html>nothing here</html>");
        assertFalse(MetadataIdentityProof.THIRD_PARTY_NAME.mayClaimNowPlaying());
        assertFalse(MetadataIdentityProof.THIRD_PARTY_CORROBORATED.mayClaimNowPlaying());
        assertTrue(MetadataIdentityProof.STATION_SELF.mayClaimNowPlaying());
        assertTrue(MetadataIdentityProof.STREAM_ECHO.mayClaimNowPlaying());
        assertTrue(MetadataIdentityProof.PLATFORM_MOUNT.mayClaimNowPlaying());
        assertFalse(MetadataIdentityProof.NONE.isUsable());
    }

    @Test void theStreamOfTheStationIsNeverTakenFromAnotherMount() {
        Fake fake = new Fake();
        // The mount of the AutoDJ carries a name, the mount of the live
        // stream does not. The name of the AutoDJ must not be used.
        fake.put("https://noasrv.example:10182/status-json.xsl", "application/json",
                "{\"icestats\":{\"source\":["
                        + "{\"listenurl\":\"https://noasrv.example:10182/autodj\","
                        + "\"title\":\"Wolfmother - Pyramid\"},"
                        + "{\"listenurl\":\"https://noasrv.example:10182/live\",\"title\":\"\"}]}}");
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                station("https://noasrv.example:10182/live", null, "Ibero"), null, "", null, fake,
                System.currentTimeMillis());
        assertFalse(resolution.isUsable(), "the name of the other mount must not be used");
    }
}
