package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.programmierecke.radiodroid2.http.MetadataHttpClient;
import net.programmierecke.radiodroid2.station.live.metadata.ExternalTimingVerifier;
import net.programmierecke.radiodroid2.station.live.metadata.SongIdentity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The measurement of the stations of the matrix against the real internet.
 *
 * <p>The test runs the search of the app itself, so that the report says
 * what the app does and not what a separate program does. It needs the
 * network, and it is therefore only run when the environment says so.</p>
 *
 * <p>The report is written to
 * {@code app/build/reports/station-coverage/coverage.json}.</p>
 */
@EnabledIfEnvironmentVariable(named = "RADIODROID_NETWORK_TESTS", matches = "true")
class StationCoverageNetworkTest {

    /** One station of the matrix. */
    private static final class Station {
        final String name, stream, home, note;

        Station(String name, String stream, String home, String note) {
            this.name = name;
            this.stream = stream;
            this.home = home;
            this.note = note;
        }
    }

    /** The matrix of the stations. */
    private static final Station[] STATIONS = {
            new Station("Ibero 90.9", "http://noasrv.caster.fm:10182/live", "https://ibero909.fm/",
                    "Icecast mount of a shared host, no tags at all"),
            new Station("Ibero 90.9.1", "http://noasrv.caster.fm:10182/stream", "https://ibero909.fm/playlist-9091",
                    "the second mount of the same host"),
            new Station("Melodia Stereo", "https://r90.letio.com/io/?gs=7000&type=master.m3u8",
                    "https://emisorascolombianas.online/melodia/", "HLS, the source the app ships with"),
            new Station("Melodia Stereo 93.5", "https://server6.globalhostla.com:9266/stream",
                    "https://circuitomelodiastereo.com/", "a second station with the same name"),
            new Station("KEXP", "https://kexp.streamguys1.com/kexp160.aac", "https://www.kexp.org/",
                    "the station keeps a play log of its own"),
            new Station("Radio Paradise", "http://stream.radioparadise.com/aac-320", "https://radioparadise.com/",
                    "the station names the song that plays"),
            new Station("SomaFM Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3",
                    "https://somafm.com/groovesalad/", "a list of songs of the station"),
            new Station("Radio Swiss Jazz", "http://stream.srg-ssr.ch/m/rsj/mp3_128",
                    "https://www.radioswissjazz.ch/", "a public broadcaster"),
            new Station("Radio Nova", "https://novazz.ice.infomaniak.ch/novazz-128.mp3", "https://www.nova.fr/",
                    "the platform is Infomaniak"),
            new Station("Jazz Radio", "https://jazzradio.ice.infomaniak.ch/jazzradio-high.mp3",
                    "https://www.jazzradio.fr/", "the platform is Infomaniak"),
            new Station("FIP", "http://icecast.radiofrance.fr/fip-hifi.aac", "https://www.fip.fr/",
                    "the station has many channels"),
            new Station("Antenne Bayern", "http://mp3channels.webradio.antenne.de/antenne",
                    "https://www.antenne.de/programm/empfang/antenne-bayern-hoeren-internet",
                    "the platform is SHOUTcast"),
            new Station("Flux FM", "https://fluxfm.streamabc.net/flx-fluxfmberlin-mp3-128-5859",
                    "https://www.fluxfm.de/", "the platform is SHOUTcast"),
            new Station("Radio Caprice Retrowave", "http://79.120.39.202:9125/", "http://radcap.ru/",
                    "an Icecast server of one station"),
            new Station("Viqui Radio", "https://www.viquiradio.cat/listen/viquiradio/viquiradio.mp3",
                    "https://www.viquiradio.cat/", "the platform is AzuraCast"),
            new Station("NTS Radio 1", "http://stream-relay-geo.ntslive.net/stream", "https://www.nts.live/",
                    "a relay of a station that publishes a schedule"),
            new Station("KCRW", "https://streams.kcrw.com/kcrw_mp3", "https://www.kcrw.com/",
                    "the station publishes a play log"),
            new Station("Triple J", "https://mediaserviceslive.akamaized.net/hls/live/2038308/triplej.m3u8",
                    "https://www.abc.net.au/triplej/", "an HLS stream of a public broadcaster")};

    /** The registry that the app ships with. */
    private static final String REGISTRY = "{\"version\":1,\"sources\":["
            + "{\"id\":\"kexp\",\"kind\":\"kexp\",\"identity\":\"kexp\","
            + "\"endpoint\":\"https://api.kexp.org/v2/plays/?limit=1\","
            + "\"streams\":[\"http://live-aacplus-64.kexp.org/kexp64.aac\","
            + "\"https://live-aacplus-64.kexp.org/kexp64.aac\"],"
            + "\"documentation\":\"https://api.kexp.org/v2/\",\"note\":\"Station-owned play log.\"},"
            + "{\"id\":\"azuratest-radio\",\"kind\":\"azuracast\",\"identity\":\"azuratest_radio\","
            + "\"endpoint\":\"https://demo.azuracast.com/api/nowplaying/azuratest_radio\","
            + "\"streams\":[\"https://demo.azuracast.com/listen/azuratest_radio/radio.mp3\","
            + "\"https://demo.azuracast.com/listen/azuratest_radio/mobile.mp3\","
            + "\"https://demo.azuracast.com/hls/azuratest_radio/live.m3u8\"],"
            + "\"documentation\":\"https://www.azuracast.com/docs/developers/now-playing/\","
            + "\"note\":\"Demonstration entry.\"},"
            + "{\"id\":\"melodia\",\"kind\":\"instant-audio\",\"identity\":\"11/melodia\","
            + "\"endpoint\":\"https://api.instant.audio/data/playlist/11/melodia\","
            + "\"streams\":[\"https://r90.letio.com/io/?gs=7000&type=master.m3u8\","
            + "\"https://c60.letio.com/ShoutcastProxy.ashx?ids=7000\"],"
            + "\"documentation\":\"https://api.instant.audio/data/playlist/11/melodia\","
            + "\"note\":\"Exact measured endpoint.\"}]}";

    /** The pattern of the name that a stream sends. */
    private static final Pattern ICY_TITLE = Pattern.compile("StreamTitle='([^']*)'");

    /** The reader of the documents of the search, with the guards of the app. */
    private static final class GuardedFetcher implements MetadataSourceResolver.Fetcher {
        private final OkHttpClient client;
        private final List<String> requested = new ArrayList<>();

        GuardedFetcher() {
            // The client of the app itself, so that the report says what the
            // app does and not what another program does.
            client = MetadataHttpClient.build(new OkHttpClient.Builder()
                    .connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS)
                    .callTimeout(8, TimeUnit.SECONDS)
                    .build());
        }

        /**
         * Forgets the addresses that were asked, so that the report of a
         * station shows only the addresses of that station.
         */
        void forget() {
            requested.clear();
        }

        @Override
        public MetadataSourceResolver.SourceDocument fetch(HttpUrl url) {
            requested.add(url.toString());
            Request request = new Request.Builder().url(url)
                    .header("Accept", "application/json,application/xml,text/xml,text/html")
                    .header("Cache-Control", "no-cache").build();
            try (Response response = client.newCall(request).execute()) {
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null || body.contentLength() > 262144) {
                    System.out.println("FETCH refused " + url + " status=" + response.code()
                            + " length=" + (body == null ? -1 : body.contentLength()));
                    return null;
                }
                String type = response.header("Content-Type", "");
                byte[] data = body.bytes();
                if (data.length > 262144) {
                    return null;
                }
                return new MetadataSourceResolver.SourceDocument(url, type,
                        new String(data, StandardCharsets.UTF_8));
            } catch (IOException unavailable) {
                System.out.println("FETCH failed " + url + " " + unavailable);
                return null;
            }
        }
    }

    /** What a stream said while it was read. */
    private static final class StreamRead {
        final List<String> titles = new ArrayList<>();
        final List<Long> positions = new ArrayList<>();
        long bytes;
        String error = "";
    }

    /**
     * Reads a stream and writes down every name that it sends.
     */
    private static StreamRead readStream(String url, int seconds) {
        StreamRead read = new StreamRead();
        Socket socket = null;
        try {
            HttpUrl parsed = HttpUrl.parse(url);
            if (parsed == null) {
                read.error = "not an address";
                return read;
            }
            String host = parsed.host();
            int port = parsed.port() > 0 ? parsed.port() : (parsed.isHttps() ? 443 : 80);
            String path = parsed.encodedPath() + (parsed.encodedQuery() == null ? "" : "?" + parsed.encodedQuery());
            socket = new Socket();
            socket.connect(new java.net.InetSocketAddress(host, port), 8000);
            socket.setSoTimeout(8000);
            OutputStream out = socket.getOutputStream();
            out.write(("GET " + path + " HTTP/1.0\r\nHost: " + parsed.host() + ":" + port
                    + "\r\nUser-Agent: RadioDroid2 station coverage\r\nIcy-MetaData: 1\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            InputStream in = socket.getInputStream();
            byte[] buffer = new byte[16384];
            StringBuilder window = new StringBuilder();
            long started = System.currentTimeMillis();
            while (System.currentTimeMillis() - started < seconds * 1000L) {
                int count = in.read(buffer);
                if (count < 0) {
                    break;
                }
                read.bytes += count;
                window.append(new String(buffer, 0, count, StandardCharsets.ISO_8859_1));
                String text = window.toString();
                int from = 0;
                Matcher matcher = ICY_TITLE.matcher(text);
                while (matcher.find(from)) {
                    String title = matcher.group(1).trim();
                    if (!title.isEmpty() && (read.titles.isEmpty() || !read.titles.get(read.titles.size() - 1).equals(title))) {
                        read.titles.add(title);
                        read.positions.add(System.currentTimeMillis() - started);
                    }
                    from = matcher.end();
                }
                if (window.length() > 8192) {
                    window.delete(0, window.length() - 1024);
                }
            }
        } catch (Exception failure) {
            read.error = failure.getClass().getSimpleName() + ": " + String.valueOf(failure.getMessage());
        } finally {
            try {
                if (socket != null) {
                    socket.close();
                }
            } catch (IOException ignored) {
                // nothing to do
            }
        }
        return read;
    }

    @Test
    void theSearchForOneStationIsTraced() throws Exception {
        GuardedFetcher fetcher = new GuardedFetcher();
        DiscoveryRegistry registry = new DiscoveryRegistry(REGISTRY);
        Station station = STATIONS[0];
        HttpUrl stream = HttpUrl.parse(station.stream);
        HttpUrl home = HttpUrl.parse(station.home);
        StationFacts facts = new StationFacts(stream, home, station.name);
        MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(facts, registry,
                "", null, fetcher, System.currentTimeMillis());
        System.out.println("TRACE home=" + station.home);
        for (String url : fetcher.requested) {
            System.out.println("TRACE   requested " + url);
        }
        for (SourceCandidate candidate : resolution.tried) {
            System.out.println("TRACE   tried " + candidate.tier.getShortName() + " " + candidate.kind
                    + " " + candidate.url + " proof=" + candidate.proof.getShortName());
        }
        System.out.println("TRACE note=" + resolution.note + " winner="
                + (resolution.winner == null ? "none" : resolution.winner.url.toString()));
        MetadataSourceResolver.SourceDocument page = fetcher.fetch(HttpUrl.parse(station.home));
        System.out.println("TRACE home document="
                + (page == null ? "null" : ("bytes=" + page.body.length() + " type=" + page.contentType
                + " songPlaces=" + SiteLinkExtractor.songPlaces(page.body, page.url, 3).size())));
    }

    @Test void everyStationOfTheMatrixIsMeasured() throws Exception {
        GuardedFetcher fetcher = new GuardedFetcher();
        DiscoveryRegistry registry = new DiscoveryRegistry(REGISTRY);
        List<String> report = new ArrayList<>();
        List<String> asked = new ArrayList<>();
        int tagless = 0;
        int withSource = 0;

        for (Station station : STATIONS) {
            long started = System.currentTimeMillis();
            fetcher.forget();
            StreamRead read = readStream(station.stream, 12);
            HttpUrl stream = HttpUrl.parse(station.stream);
            HttpUrl home = HttpUrl.parse(station.home);
            StationFacts facts = new StationFacts(stream, home, station.name);

            MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(facts, registry,
                    "", null, fetcher, System.currentTimeMillis());

            String embedded = read.titles.isEmpty() ? "none" : String.join(" | ", read.titles);
            String source = resolution.winner == null ? "none" : resolution.winner.url.toString();
            String tier = resolution.winner == null ? "none" : resolution.winner.tier.getShortName();
            String proof = resolution.winner == null ? "none" : resolution.winner.proof.getShortName();
            long age = -1;
            if (resolution.track != null && resolution.track.songStartMillis > 0) {
                age = (System.currentTimeMillis() - resolution.track.songStartMillis) / 1000;
            }
            boolean tags = !read.titles.isEmpty();
            if (!tags) {
                tagless++;
            }
            if (resolution.isUsable()) {
                withSource++;
            }
            report.add(String.format(Locale.ROOT,
                    "%s\t%s\tembedded=%s\tsource=%s\ttier=%s\tproof=%s\tsongStartAge=%s\t"
                            + "documents=%s\tasked=%s\tnote=%s\terror=%s",
                    station.name, station.stream, embedded, source, tier, proof, age,
                    resolution.tried.size(), fetcher.requested.size(),
                    station.note, read.error.isEmpty() ? "-" : read.error));
            System.out.println("COVERAGE " + report.get(report.size() - 1));
            asked.add("# " + station.name + " (" + station.stream + ")");
            for (String request : fetcher.requested) {
                asked.add("   " + request);
                System.out.println("   asked " + request);
            }
            System.out.println("   requests so far: " + fetcher.requested.size()
                    + ", elapsed " + ((System.currentTimeMillis() - started) / 1000) + " s");
        }

        Path folder = Paths.get("build", "reports", "station-coverage");
        Files.createDirectories(folder);
        Path file = folder.resolve("coverage.txt");
        Files.write(file, report, StandardCharsets.UTF_8);
        Path fileOfAsked = folder.resolve("coverage-requests.txt");
        Files.write(fileOfAsked, asked, StandardCharsets.UTF_8);
        System.out.println("stations: " + STATIONS.length + ", without usable tags: " + tagless
                + ", with a source found: " + withSource);
        System.out.println("report: " + file.toAbsolutePath());
        assertTrue(STATIONS.length >= 12, "the matrix needs at least twelve stations");
        assertTrue(tagless >= 5, "at least five streams must carry no usable tags");
    }

    /**
     * The key of a song, as the app builds it, so that the report can say
     * whether the name of the stream and the name of the source are the same
     * song.
     */
    @Test void theKeyOfASongIsTheSameOnBothSides() {
        // The order of the key is deterministic, but the proof itself compares
        // the two parts without depending on whether the stream wrote
        // Artist - Title or Title - Artist.
        assertEquals(SongIdentity.key("Artist") + "\0" + SongIdentity.key("Title"),
                ExternalTimingVerifier.songKey("Artist", "Title"));
    }
}
