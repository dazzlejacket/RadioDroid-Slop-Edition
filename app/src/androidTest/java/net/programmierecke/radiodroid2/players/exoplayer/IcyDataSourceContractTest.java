package net.programmierecke.radiodroid2.players.exoplayer;

import android.net.Uri;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

/** Socket tests only: never writes preferences, stations, Favorites or History. */
public class IcyDataSourceContractTest {
    private IcyDataSource source() {
        return new IcyDataSource(new OkHttpClient(), new TransferListener() {
            public void onTransferInitializing(DataSource s, DataSpec d, boolean network) {}
            public void onTransferStart(DataSource s, DataSpec d, boolean network) {}
            public void onBytesTransferred(DataSource s, DataSpec d, boolean network, int count) {}
            public void onTransferEnd(DataSource s, DataSpec d, boolean network) {}
        }, new IcyDataSource.IcyDataSourceListener() {
            public void onDataSourceConnected() {}
            public void onDataSourceConnectionLost() {}
            public void onDataSourceConnectionLostIrrecoverably() {}
            public void onDataSourceShoutcastInfo(ShoutcastInfo info) {}
            public void onDataSourceStreamLiveInfo(StreamLiveInfo info) {}
            public void onDataSourceBytesRead(byte[] buffer, int offset, int length) {}
        });
    }

    @Test public void relativeHlsSegmentsResolveAgainstTheFinalRedirectedPlaylist() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/cdn/session/index.m3u8"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "application/x-mpegurl")
                    .setBody("#EXTM3U\n#EXTINF:10,\naudio.ts\n"));
            IcyDataSource source = source();
            try {
                source.open(new DataSpec(Uri.parse(server.url("/live/account/example/32.m3u8").toString())));
                assertEquals(server.url("/cdn/session/index.m3u8").toString(), source.getUri().toString());
                assertEquals(server.url("/cdn/session/audio.ts").toString(),
                        java.net.URI.create(source.getUri().toString()).resolve("audio.ts").toString());
                assertEquals(200, source.getResponseCode());
            } finally { source.close(); }
        }
    }

    @Test public void httpFailuresRemainTypedAndCarryResponseHeaders() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "60").setBody("unavailable"));
            IcyDataSource source = source();
            try {
                source.open(new DataSpec(Uri.parse(server.url("/stream").toString())));
                fail("Expected an HTTP failure");
            } catch (HttpDataSource.InvalidResponseCodeException expected) {
                assertEquals(503, expected.responseCode);
                assertTrue(expected.headerFields.keySet().stream().anyMatch(k -> k.equalsIgnoreCase("Retry-After")));
            } finally { source.close(); }
        }
    }
}
