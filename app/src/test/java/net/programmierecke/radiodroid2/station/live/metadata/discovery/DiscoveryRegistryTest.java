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
    }
    @Test void unknownVersionOrUnsafeEndpointFailsClosed() throws Exception {
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("\"version\": 1", "\"version\": 2")));
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("https://api.kexp.org", "http://api.kexp.org")));
        assertThrows(Exception.class, () -> new DiscoveryRegistry(asset().replace("https://api.kexp.org", "https://user:secret@api.kexp.org")));
    }
}
