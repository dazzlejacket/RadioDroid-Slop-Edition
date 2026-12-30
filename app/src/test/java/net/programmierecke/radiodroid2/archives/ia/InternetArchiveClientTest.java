package net.programmierecke.radiodroid2.archives.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import org.junit.jupiter.api.Test;

/** The requests of the Internet Archive client, without network access. */
class InternetArchiveClientTest {

    @Test
    void searchAsksTheArchiveForThePublicationDate() {
        AtomicReference<List<String>> fields = new AtomicReference<>();
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            fields.set(chain.request().url().queryParameterValues("fl[]"));
            return fixture(chain, "{\"response\":{\"numFound\":0,\"docs\":[]}}");
        }).build();

        InternetArchiveClient.Outcome<InternetArchiveJson.SearchAnswer> answer =
                new InternetArchiveClient(http).search("collection:(radio)", null, null, 1,
                        null, "Internet Archive");

        assertTrue(answer.successful);
        assertTrue(fields.get().contains("date"), "the search asks for the published date");
    }

    private static Response fixture(Interceptor.Chain chain, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("fixture")
                .header("Content-Type", "application/json")
                .body(ResponseBody.create(MediaType.get("application/json"), body))
                .build();
    }
}
