package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Versioned, bundled exact stream-to-source associations. No station-name heuristics. */
public final class DiscoveryRegistry {
    public static final class Entry {
        public final String id, kind, identity;
        public final HttpUrl endpoint;
        private final List<HttpUrl> streams = new ArrayList<>();

        Entry(JSONObject json) throws JSONException {
            id = json.getString("id");
            kind = json.getString("kind");
            identity = json.getString("identity");
            endpoint = HttpUrl.get(json.getString("endpoint"));
            if (!DiscoverySecurity.allowedUrl(endpoint.newBuilder().query(null).build()) || !endpoint.isHttps()
                    || !DiscoveryParsers.supports(kind) || id.isEmpty() || identity.isEmpty()
                    || json.getString("documentation").isEmpty()) {
                throw new JSONException("Invalid metadata source");
            }
            JSONArray urls = json.getJSONArray("streams");
            for (int i = 0; i < urls.length(); i++) {
                HttpUrl stream = HttpUrl.get(urls.getString(i));
                if (!DiscoverySecurity.allowedUrl(stream.newBuilder().query(null).build())) {
                    throw new JSONException("Unsafe stream");
                }
                streams.add(stream);
            }
            if (streams.isEmpty()) throw new JSONException("Missing stream identity");
            if (kind.equals("instant-audio") && (!identity.equals("11/melodia")
                    || !endpoint.toString().equals("https://api.instant.audio/data/playlist/11/melodia"))) {
                throw new JSONException("Unapproved Instant Audio endpoint");
            }
        }

        boolean matches(HttpUrl stream) {
            return streams.contains(stream);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public DiscoveryRegistry(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("version") != 1) throw new JSONException("Unknown registry version");
        JSONArray sources = root.getJSONArray("sources");
        for (int i = 0; i < sources.length(); i++) {
            Entry entry = new Entry(sources.getJSONObject(i));
            for (Entry other : entries) {
                if (other.id.equals(entry.id)) throw new JSONException("Duplicate source id");
            }
            entries.add(entry);
        }
    }

    public Entry find(HttpUrl stream, String manualId) {
        Entry found = null;
        for (Entry entry : entries) {
            if (entry.matches(stream) && (manualId.isEmpty() || manualId.equals(entry.id))) {
                if (found != null) return null;
                found = entry;
            }
        }
        return found;
    }
}
