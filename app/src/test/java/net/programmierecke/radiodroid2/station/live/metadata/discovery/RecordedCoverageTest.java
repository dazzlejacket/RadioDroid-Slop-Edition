package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;
import org.junit.jupiter.api.Test;

class RecordedCoverageTest {
    @Test void capturedUnregisteredStationsBindByAdvertisedUrlsNotRegistryEntries() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(InputStream input=getClass().getResourceAsStream("/metadata-coverage/recorded-public-sources.json")) {
            assertNotNull(input);byte[] bytes=new byte[4096];int n;
            while((n=input.read(bytes))!=-1)data.write(bytes,0,n);
        }
        JSONArray rows=new JSONArray(new String(data.toByteArray(),StandardCharsets.UTF_8));
        int azura=0,icecast=0;
        for(int i=0;i<rows.length();i++) {
            JSONObject row=rows.getJSONObject(i);
            String stamp=row.getString("observed_at").replaceAll("\\.\\d+\\+00:00$","+00:00");
            long now=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",Locale.US).parse(stamp).getTime();
            HttpUrl stream=HttpUrl.get(row.getString("stream"));
            String payload=row.getJSONObject("payload").toString(), kind=row.getString("kind");
            DiscoveryTrack match=DiscoveryParsers.parse(kind,"application/json",payload,stream,"",now);
            assertNotNull(match,stream.toString());
            assertFalse(match.requiresAudioIdentity);
            HttpUrl wrong=stream.newBuilder().encodedPath("/not-this-station").build();
            assertNull(DiscoveryParsers.parse(kind,"application/json",payload,wrong,"",now));
            if(kind.equals("azuracast"))azura++;else icecast++;
        }
        assertTrue(azura>=3);assertTrue(icecast>=1);
    }
}
