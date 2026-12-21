package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import okhttp3.HttpUrl;
import org.junit.jupiter.api.Test;

class DiscoveryRegistryTest {
    static String asset() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")), StandardCharsets.UTF_8);
    }
    @Test void bundledRegistryMatchesExactStreamsAndManualId() throws Exception {
        DiscoveryRegistry registry = new DiscoveryRegistry(asset());
        HttpUrl stream = HttpUrl.get("http://live-aacplus-64.kexp.org/kexp64.aac");
        assertEquals("kexp", registry.find(stream, "").id);
        assertNotNull(registry.find(stream, "kexp"));
        assertNull(registry.find(stream, "other"));
        assertNull(registry.find(HttpUrl.get("http://live-aacplus-64.kexp.org/other.aac"), "kexp"));
        assertEquals("melodia", registry.find(HttpUrl.get("https://c60.letio.com/ShoutcastProxy.ashx?ids=7000"), "").id);
        assertNull(registry.find(HttpUrl.get("https://c60.letio.com/ShoutcastProxy.ashx?ids=7001"), ""));
        // KALX matches by all Radio Browser stream URLs and by unambiguous homepage host
        assertEquals("scrobbleradio-kalx", registry.find(HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-128.mp3"), "").id);
        assertEquals("scrobbleradio-kalx", registry.find(HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-320.aac"), "").id);
        assertEquals("scrobbleradio-kalx", registry.find(new StationFacts(
                HttpUrl.get("https://stream.kalx.berkeley.edu:8443/other.mp3"),
                HttpUrl.get("https://www.kalx.berkeley.edu/"),
                "KALX"), "").id);
        assertEquals("spinitron", registry.find(HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-128.mp3"), "").kind);
        assertEquals("npr-cadence", registry.find(HttpUrl.get("https://ais-sa3.cdnstream1.com/2557_128.mp3"), "").kind);
        assertEquals("npr-composer", registry.find(HttpUrl.get("https://playerservices.streamtheworld.com/api/livestream-redirect/WRURFM.mp3"), "").kind);
    }
    @Test void unknownVersionOrUnsafeEndpointFailsClosed() throws Exception {
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("\"version\": 1", "\"version\": 2")));
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("https://api.kexp.org", "http://api.kexp.org")));
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("https://api.kexp.org", "https://user:secret@api.kexp.org")));
    }
}
