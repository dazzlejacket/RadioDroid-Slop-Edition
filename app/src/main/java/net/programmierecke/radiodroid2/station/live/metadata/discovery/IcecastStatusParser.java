package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** A shared origin must match exactly one mount, including case and query. */
final class IcecastStatusParser {
    private IcecastStatusParser() { }

    static DiscoveryTrack parse(String body, HttpUrl stream) throws JSONException {
        Object value = new JSONObject(body).getJSONObject("icestats").opt("source");
        JSONArray sources = value instanceof JSONArray ? (JSONArray) value : new JSONArray();
        if (value instanceof JSONObject) sources.put(value);
        JSONObject match = null;
        for (int i = 0; i < sources.length(); i++) {
            JSONObject source = sources.getJSONObject(i);
            HttpUrl url = HttpUrl.parse(source.optString("listenurl"));
            if (url != null && url.host().equals(stream.host()) && url.port() == stream.port()
                    && url.encodedPath().equals(stream.encodedPath())
                    && java.util.Objects.equals(url.encodedQuery(), stream.encodedQuery())) {
                if (match != null) return null;
                match = source;
            }
        }
        if (match == null) return null;
        return new DiscoveryTrack(DiscoveryParsers.text(match, "artist"), DiscoveryParsers.text(match, "title"),
                DiscoveryParsers.timestamp(match.optString("metadata_updated")));
    }
}
