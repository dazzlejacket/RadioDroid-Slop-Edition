import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveredSong;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.GenericSongParser;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.SiteLinkExtractor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import okhttp3.HttpUrl;

/** Prints what the reader of the app finds in a document. */
public class Probe {
    public static void main(String[] args) throws Exception {
        String body = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, System.currentTimeMillis());
        for (DiscoveredSong song : songs) {
            System.out.println("artist=[" + song.artist + "] title=[" + song.title + "] start="
                    + song.startMillis + " live=" + song.live);
        }
        System.out.println("count=" + songs.size());
        if (args.length > 1) {
            HttpUrl base = HttpUrl.parse(args[1]);
            System.out.println("--- song places ---");
            for (HttpUrl url : SiteLinkExtractor.songPlaces(body, base, 6)) {
                System.out.println("  " + url + " score=" + SiteLinkExtractor.scoreOf(url, base));
            }
            System.out.println("--- data places ---");
            for (HttpUrl url : SiteLinkExtractor.dataPlaces(body, base, 6)) {
                System.out.println("  " + url + " score=" + SiteLinkExtractor.scoreOf(url, base));
            }
        }
    }
}
