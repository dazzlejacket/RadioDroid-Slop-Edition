import java.nio.file.Files;
import java.nio.file.Path;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryParsers;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryTrack;
import okhttp3.HttpUrl;
import org.json.JSONArray;
import org.json.JSONObject;

class FeedAcceptance {
    public static void main(String[] args) throws Exception {
        String catalogue = Files.readString(Path.of(args[0]));
        DiscoveryRegistry registry = new DiscoveryRegistry(catalogue);
        JSONArray sources = new JSONObject(catalogue).getJSONArray("sources");
        Path snapshots = Path.of(args[1]);
        int matched = 0;
        int accepted = 0;
        int captured = 0;
        for (int i = 0; i < sources.length(); i++) {
            JSONObject source = sources.getJSONObject(i);
            String id = source.getString("id");
            if (!id.startsWith("scrobbleradio-")) continue;
            JSONArray streams = source.getJSONArray("streams");
            for (int j = 0; j < streams.length(); j++) {
                HttpUrl url = HttpUrl.get(streams.getString(j));
                DiscoveryRegistry.Entry match = registry.find(url, "");
                if (match == null || !id.equals(match.id)) {
                    throw new AssertionError("Wrong automatic mapping: " + id);
                }
                if (registry.find(url.newBuilder().addPathSegment("unmapped-test").build(), "") != null) {
                    throw new AssertionError("Inexact match: " + id);
                }
                matched++;
            }
            Path headers = snapshots.resolve(id + ".headers");
            if (!Files.exists(headers)) continue;
            captured++;
            var header = Files.readAllLines(headers);
            long now = Long.parseLong(header.get(1));
            String body = Files.readString(snapshots.resolve(id + ".body"));
            HttpUrl stream = HttpUrl.get(streams.getString(0));
            DiscoveryRegistry.Entry entry = registry.find(stream, "");
            DiscoveryTrack track = DiscoveryParsers.parse(entry.kind, header.get(0), body, stream,
                    entry.identity, now, entry.config);
            if (track == null) {
                String result = "rejected";
                JSONObject untimed = entry.config == null ? new JSONObject() : new JSONObject(entry.config.toString());
                untimed.remove("timestampPath");
                if (DiscoveryParsers.parse(entry.kind, header.get(0), body, stream,
                        entry.identity, now, untimed) != null) {
                    result = "rejected by timestamp";
                } else if (DiscoveryParsers.parse(entry.kind, "application/json", body, stream,
                        entry.identity, now, untimed) != null) {
                    result = "rejected by content type";
                }
                System.out.println(id + "\t" + result);
                continue;
            }
            accepted++;
            System.out.println(id + "\taccepted\t" + track.artist + " / " + track.title
                    + "\tartwork=" + !track.artworkUrl.isEmpty()
                    + "\ttimestamp=" + (track.stamp != 0));
        }
        System.out.printf("%d exact stream URLs, %d snapshots, %d accepted by production parser%n",
                matched, captured, accepted);
    }
}
