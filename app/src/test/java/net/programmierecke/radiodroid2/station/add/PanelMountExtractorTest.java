package net.programmierecke.radiodroid2.station.add;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules that read the addresses of the streams out of the answer of a
 * panel of a server of streams.
 */
class PanelMountExtractorTest {

    @Test void theMountsOfAnAzuracastAreRead() {
        String body = "{\"station\":{\"name\":\"Example\",\"mounts\":["
                + "{\"url\":\"https://stream.example.org/live.mp3\",\"type\":\"stream\"},"
                + "{\"url\":\"https://stream.example.org/other.mp3\",\"type\":\"stream\"}]}}";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/api/nowplaying");

        assertEquals(2, mounts.size());
        assertTrue(mounts.contains("https://stream.example.org/live.mp3"));
        assertTrue(mounts.contains("https://stream.example.org/other.mp3"));
    }

    @Test void theListOfAnAzuracastIsRead() {
        String body = "[{\"station\":{\"mounts\":[{\"url\":\"https://a.example.org/s\"}]}},"
                + "{\"station\":{\"mounts\":[{\"url\":\"https://b.example.org/s\"}]}}]";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/api/nowplaying");

        assertEquals(2, mounts.size());
    }

    @Test void theSourceOfAnIcecastIsRead() {
        String body = "{\"icestats\":{\"source\":{\"server_name\":\"Example\","
                + "\"listenurl\":\"https://stream.example.org/live\"}}}";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/status-json.xsl");

        assertEquals(1, mounts.size());
        assertEquals("https://stream.example.org/live", mounts.get(0));
    }

    @Test void theListOfTheSourcesOfAnIcecastIsRead() {
        String body = "{\"icestats\":{\"source\":["
                + "{\"listenurl\":\"https://a.example.org/live\"},"
                + "{\"listenurl\":\"https://b.example.org/live\"}]}}";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/status-json.xsl");

        assertEquals(2, mounts.size());
    }

    @Test void theListOfTheStreamsOfAShoutcastIsRead() {
        String body = "{\"streams\":[{\"id\":1,\"streampath\":\"/live\",\"listenurl\":\"https://s.example.org/live;\"}]}";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/statistics?json=1");

        assertTrue(mounts.contains("https://s.example.org/live;"));
    }

    @Test void thePanelOfAnIcecastInXmlIsRead() {
        String body = "<icestats><source server_name=\"Example\" listenurl=\"https://stream.example.org/live\"/></icestats>";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/status-json.xsl");

        assertEquals(1, mounts.size());
        assertEquals("https://stream.example.org/live", mounts.get(0));
    }

    @Test void aRelativeAddressIsMadeWhole() {
        String body = "{\"icestats\":{\"source\":{\"listenurl\":\"/live\"}}}";

        List<String> mounts = PanelMountExtractor.mountsOf(body, "https://example.org/status-json.xsl");

        assertEquals(1, mounts.size());
        assertEquals("https://example.org/live", mounts.get(0));
    }

    @Test void anAnswerThatNamesNoStreamNamesNoStream() {
        assertTrue(PanelMountExtractor.mountsOf(null, null).isEmpty());
        assertTrue(PanelMountExtractor.mountsOf("", null).isEmpty());
        assertTrue(PanelMountExtractor.mountsOf("{\"station\":{\"name\":\"Example\"}}", null).isEmpty());
        assertTrue(PanelMountExtractor.mountsOf("not json at all", null).isEmpty());
        assertTrue(PanelMountExtractor.mountsOf("<broken", null).isEmpty());
    }

    @Test void aMountThatIsNoStreamIsLeftAway() {
        String body = "{\"station\":{\"mounts\":[{\"url\":\"https://example.org/style.css\"}]}}";

        assertTrue(PanelMountExtractor.mountsOf(body, "https://example.org/api/nowplaying").isEmpty());
    }
}
