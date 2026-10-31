package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;

/** Platform rules, not a station catalogue. Returned data must still bind the exact stream URL. */
public final class PlatformEndpointResolver {
    public static final class Endpoint {
        public final HttpUrl url;
        public final String kind;
        Endpoint(HttpUrl url, String kind) { this.url = url; this.kind = kind; }
    }
    private PlatformEndpointResolver() { }

    public static boolean safeStream(HttpUrl stream) {
        if (DiscoverySecurity.allowedUrl(stream)) return true;
        if (stream == null || !DiscoverySecurity.allowedUrl(stream.newBuilder().query(null).build())) return false;
        return stream.querySize() == 1 && "sid".equals(stream.queryParameterName(0))
                && stream.queryParameterValue(0) != null && stream.queryParameterValue(0).matches("[1-9][0-9]{0,5}");
    }

    public static List<Endpoint> resolve(HttpUrl stream) {
        List<Endpoint> endpoints = new ArrayList<>();
        if (!safeStream(stream)) return endpoints;
        HttpUrl origin = stream.newBuilder().query(null).fragment(null).encodedPath("/").build();
        List<String> path = stream.pathSegments();
        if (path.size() >= 3 && (path.get(0).equals("listen") || path.get(0).equals("hls"))
                && path.get(1).matches("[a-zA-Z0-9_-]{1,100}")) {
            endpoints.add(new Endpoint(origin.newBuilder().encodedPath("/api/nowplaying/" + path.get(1)).build(), "azuracast"));
        }
        endpoints.add(new Endpoint(origin.newBuilder().encodedPath("/status-json.xsl").build(), "icecast"));
        endpoints.add(new Endpoint(origin.newBuilder().encodedPath("/statistics").query("json=1").build(), "shoutcast-json"));
        endpoints.add(new Endpoint(origin.newBuilder().encodedPath("/api/nowplaying").build(), "azuracast"));
        // AzuraCast commonly serves audio on :8000 and the public API on HTTPS :443.
        // A response from this candidate cannot match by host/name alone: its mounts must contain stream.
        if (stream.port() != 443 && !stream.host().matches("[0-9.]+")) {
            endpoints.add(new Endpoint(origin.newBuilder().scheme("https").port(443)
                    .encodedPath("/api/nowplaying").build(), "azuracast"));
        }
        return endpoints;
    }
}
