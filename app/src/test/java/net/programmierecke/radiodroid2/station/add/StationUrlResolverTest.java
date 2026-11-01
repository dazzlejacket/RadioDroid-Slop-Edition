package net.programmierecke.radiodroid2.station.add;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The steps of the search for the stream of a station.
 */
class StationUrlResolverTest {

    /**
     * A world that answers from what the test put into it.
     */
    private static final class FakeWorld implements ResolverEnvironment {
        final Map<String, Boolean> playable = new HashMap<>();
        final Map<String, String> documents = new HashMap<>();
        final Map<String, String> types = new HashMap<>();
        final List<ResolverEnvironment.DirectoryStation> directory = new ArrayList<>();
        final List<String> probed = new ArrayList<>();
        String tlsBlockedUrl = null;

        void playable(String url) {
            playable.put(url, true);
        }

        void document(String url, String body) {
            documents.put(url, body);
        }

        @Override
        public StreamProber.ProbeResult probe(String url) {
            probed.add(url);
            if (url.equals(tlsBlockedUrl)) {
                return new StreamProber.ProbeResult(false, null, url, 0, true);
            }
            if (playable.containsKey(url)) {
                return new StreamProber.ProbeResult(true, "audio/mpeg", url, 200, false);
            }
            return new StreamProber.ProbeResult(false, "text/html", url, 200, false);
        }

        @Override
        public Document read(String url) {
            String body = documents.get(url);
            if (body == null) {
                return null;
            }
            return new Document(url, types.get(url), body);
        }

        @Override
        public List<DirectoryStation> searchDirectory(String keywords, int limit) {
            return directory;
        }
    }

    @Test void anAddressThatAlreadyServesAStreamIsTakenAtOnce() {
        FakeWorld world = new FakeWorld();
        world.playable("https://example.org/stream");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/stream", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(1, resolution.candidates.size());
        assertEquals(StreamCandidate.Origin.TYPED, resolution.candidates.get(0).origin);
        // Nothing else was asked about: the stream was already found.
        assertEquals(1, world.probed.size());
    }

    @Test void anAddressWithoutASchemeIsMadeWholeBeforeItIsAsked() {
        FakeWorld world = new FakeWorld();
        world.playable("https://example.org/stream");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("example.org/stream", null);

        assertTrue(resolution.isUsable());
        assertTrue(world.probed.contains("https://example.org/stream"));
    }

    @Test void aServerThatRefusesTheHandshakeIsNotAStream() {
        FakeWorld world = new FakeWorld();
        world.tlsBlockedUrl = "https://example.org/stream";
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/stream", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
        assertTrue(resolution.tlsBlocked);
    }

    @Test void theDirectoryIsAskedWhenTheAddressIsNotAStream() {
        FakeWorld world = new FakeWorld();
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-1", "Classic FM",
                "https://stream.example.org/live", "https://example.org/", "", "", "", ""));
        // Every address that the app offers is asked before it is offered.
        world.playable("https://stream.example.org/live");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.DIRECTORY, resolution.candidates.get(0).origin);
    }

    @Test void aStationOfTheDirectoryThatDoesNotPlayIsNotOffered() {
        FakeWorld world = new FakeWorld();
        // The directory knows the station, but the stream does not play.
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-1", "Classic FM",
                "https://stream.example.org/live", "https://example.org/", "", "", "", ""));
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
        assertTrue(world.probed.contains("https://stream.example.org/live"));
    }

    @Test void aStationOfTheDirectoryWithAnotherPageIsAnotherStation() {
        FakeWorld world = new FakeWorld();
        // The directory knows a station whose name holds the same word, but
        // whose page of the station is a different one.
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-1", "Other FM",
                "https://stream.other.org/live", "https://other.org/", "", "", "", ""));
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
    }

    @Test void twoStationsOfTheDirectoryAreAQuestionToTheUser() {
        FakeWorld world = new FakeWorld();
        // The branches of one network publish the same page of their brand.
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-1", "Radio One",
                "https://one.example.org/live", "https://example.org/", "", "", "", ""));
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-2", "Radio Two",
                "https://two.example.org/live", "https://example.org/", "", "", "", ""));
        world.playable("https://one.example.org/live");
        world.playable("https://two.example.org/live");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        // The app must never choose one of them on its own.
        assertEquals(Resolution.Outcome.AMBIGUOUS, resolution.outcome);
        assertEquals(2, resolution.candidates.size());
    }

    @Test void theStreamIsFoundInThePageOfTheStation() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html><audio src=\"https://stream.example.org/live.mp3\"></audio></html>");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.PAGE, resolution.candidates.get(0).origin);
    }

    @Test void anAddressInAPageThatIsNoStreamIsNeverOffered() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/",
                "<html><img src=\"https://example.org/banner.jpg\"><a href=\"https://example.org/ad.mp3\">ad</a></html>");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
    }

    @Test void theStreamIsFoundInTheScriptsOfThePage() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html><script src=\"/player.js\"></script></html>");
        world.document("https://example.org/player.js", "var streamUrl = 'https://stream.example.org/live.mp3';");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.SCRIPT, resolution.candidates.get(0).origin);
    }

    @Test void theStreamIsFoundInThePanelOfTheServer() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html>nothing here</html>");
        // The panel of an azuracast names the mounts of the streams. It does
        // not serve the sound of the station itself.
        world.document("https://example.org/api/nowplaying",
                "{\"station\":{\"name\":\"Example\",\"mounts\":[{\"url\":\"https://stream.example.org/live.mp3\","
                        + "\"type\":\"stream\"}]}}");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.PANEL, resolution.candidates.get(0).origin);
        assertEquals("https://stream.example.org/live.mp3", resolution.candidates.get(0).streamUrl);
    }

    @Test void theStreamIsFoundInThePanelOfAnIcecast() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html>nothing here</html>");
        world.document("https://example.org/status-json.xsl",
                "{\"icestats\":{\"source\":{\"server_name\":\"Example\","
                        + "\"listenurl\":\"https://stream.example.org/live\"}}}");
        world.playable("https://stream.example.org/live");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.PANEL, resolution.candidates.get(0).origin);
    }

    @Test void aPanelThatNamesNoStreamFindsNothing() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html>nothing here</html>");
        world.document("https://example.org/api/nowplaying", "{\"station\":{\"name\":\"Example\"}}");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
    }

    @Test void theStreamIsFoundInAPlayerOfAnotherSite() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/",
                "<html><iframe src=\"https://player.example.net/embed/123\"></iframe></html>");
        world.document("https://player.example.net/embed/123",
                "<html>var audioSrc = \"https://stream.example.org/live.mp3\";</html>");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.EMBED, resolution.candidates.get(0).origin);
    }

    @Test void aVideoOfAnotherSiteIsNeverRead() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/",
                "<html><iframe src=\"https://www.youtube.com/embed/xyz\"></iframe></html>");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
        assertFalse(world.documents.containsKey("https://www.youtube.com/embed/xyz"));
    }

    @Test void twoStreamsInAPageAreAQuestionToTheUser() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/",
                "<html><audio src=\"https://a.example.org/live.mp3\"></audio>"
                        + "<audio src=\"https://b.example.org/live.mp3\"></audio></html>");
        world.playable("https://a.example.org/live.mp3");
        world.playable("https://b.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.AMBIGUOUS, resolution.outcome);
        assertEquals(2, resolution.candidates.size());
    }

    @Test void theStepsAreReportedToTheUser() {
        FakeWorld world = new FakeWorld();
        world.playable("https://example.org/stream");
        StationUrlResolver resolver = new StationUrlResolver(world);
        List<ResolverStage> seen = new ArrayList<>();

        resolver.resolve("https://example.org/stream", seen::add);

        assertEquals(1, seen.size());
        assertEquals(ResolverStage.CHECKING_URL, seen.get(0));
    }

    @Test void theStepsOfAFullSearchAreReportedInOrder() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/", "<html><audio src=\"https://stream.example.org/live.mp3\"></audio></html>");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);
        List<ResolverStage> seen = new ArrayList<>();

        resolver.resolve("https://example.org/", seen::add);

        assertTrue(seen.contains(ResolverStage.CHECKING_URL));
        assertTrue(seen.contains(ResolverStage.FINDING_STATION));
        assertTrue(seen.contains(ResolverStage.TESTING_STREAMS));
        assertEquals(ResolverStage.CHECKING_URL, seen.get(0));
    }

    @Test void anAddressThatIsNoAddressIsGivenUpAtOnce() {
        FakeWorld world = new FakeWorld();
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("mailto:someone@example.org", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
        assertTrue(world.probed.isEmpty());
    }

    @Test void everyAddressIsAskedOnlyOnce() {
        FakeWorld world = new FakeWorld();
        world.document("https://example.org/",
                "<html><audio src=\"https://stream.example.org/live.mp3\"></audio>"
                        + "<script>var s = 'https://stream.example.org/live.mp3';</script></html>");
        world.playable("https://stream.example.org/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        resolver.resolve("https://example.org/", null);

        Set<String> distinct = new HashSet<>(world.probed);
        assertEquals(distinct.size(), world.probed.size());
    }

    @Test void aHostOfTheNetworkOfTheUserThatThePageNamesIsNotAsked() {
        FakeWorld world = new FakeWorld();
        // The page of the station names a host of the network of the user.
        // The user did not ask for that host, so the app must not knock on
        // that door.
        world.document("https://example.org/",
                "<html><audio src=\"http://192.168.1.20:8000/live.mp3\"></audio></html>");
        world.playable("http://192.168.1.20:8000/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
        assertFalse(world.probed.contains("http://192.168.1.20:8000/live.mp3"));
    }

    @Test void theStationOfTheUserInItsOwnNetworkIsStillFound() {
        FakeWorld world = new FakeWorld();
        // The user gives the address of a station of its own network. The
        // door the user opened stays open.
        world.document("http://192.168.1.20:8000/",
                "<html><audio src=\"http://192.168.1.20:8000/live.mp3\"></audio></html>");
        world.playable("http://192.168.1.20:8000/live.mp3");
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("http://192.168.1.20:8000/", null);

        assertEquals(Resolution.Outcome.FOUND, resolution.outcome);
        assertEquals(StreamCandidate.Origin.PAGE, resolution.candidates.get(0).origin);
    }

    @Test void aHostOfTheNetworkOfTheUserThatTheDirectoryNamesIsNotAsked() {
        FakeWorld world = new FakeWorld();
        world.directory.add(new ResolverEnvironment.DirectoryStation("uuid-1", "Classic FM",
                "http://10.0.0.5:8000/live", "https://example.org/", "", "", "", ""));
        StationUrlResolver resolver = new StationUrlResolver(world);

        Resolution resolution = resolver.resolve("https://example.org/", null);

        assertEquals(Resolution.Outcome.NOT_FOUND, resolution.outcome);
    }
}
