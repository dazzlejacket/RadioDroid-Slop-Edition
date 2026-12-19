package net.programmierecke.radiodroid2.utils;

import androidx.annotation.NonNull;

import com.bumptech.glide.Registry;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;
import com.bumptech.glide.signature.ObjectKey;

import net.programmierecke.radiodroid2.http.MetadataHttpClient;

import java.io.InputStream;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Artwork emitted by a station feed uses its own guarded HTTP client and Glide cache keys. */
public final class StationArtworkUrl {
    private static final String PREFIX = "station-cover:";
    private static final long MAX_IMAGE_BYTES = 4 * 1024 * 1024L;
    private final String address;

    private StationArtworkUrl(String address) {
        this.address = address;
    }

    public static String fromFeed(String text) {
        if (net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher.isPlaceholder(text)) {
            return "";
        }
        HttpUrl url = HttpUrl.parse(text);
        if (url == null || !url.isHttps() || !url.username().isEmpty() || !url.password().isEmpty()) {
            return "";
        }
        if (url.host().equals("broadcaster.live365.com")
                && url.encodedPath().equals("/static/assets/img/blankart.jpg")) {
            return "";
        }
        return PREFIX + url;
    }

    public static Object model(String address) {
        return address != null && address.startsWith(PREFIX)
                ? new StationArtworkUrl(address.substring(PREFIX.length())) : address;
    }

    public static void register(Registry registry, OkHttpClient shared) {
        OkHttpClient client = MetadataHttpClient.build(shared).newBuilder().addInterceptor(chain -> {
            HttpUrl url = chain.request().url();
            if (!url.isHttps() || !url.username().isEmpty() || !url.password().isEmpty()) {
                throw new java.io.IOException("Invalid station artwork URL");
            }
            try (Response response = chain.proceed(chain.request())) {
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null || body.contentType() == null
                        || !"image".equals(body.contentType().type())
                        || body.source().request(MAX_IMAGE_BYTES + 1)) {
                    throw new java.io.IOException("Invalid station artwork response");
                }
                return response.newBuilder().body(response.peekBody(MAX_IMAGE_BYTES)).build();
            }
        }).build();
        registry.prepend(StationArtworkUrl.class, InputStream.class,
                new ModelLoaderFactory<StationArtworkUrl, InputStream>() {
                    @NonNull
                    @Override
                    public ModelLoader<StationArtworkUrl, InputStream> build(@NonNull MultiModelLoaderFactory factory) {
                        OkHttpUrlLoader http = new OkHttpUrlLoader(client);
                        return new ModelLoader<StationArtworkUrl, InputStream>() {
                            @Override
                            public LoadData<InputStream> buildLoadData(@NonNull StationArtworkUrl model,
                                                                        int width, int height,
                                                                        @NonNull Options options) {
                                LoadData<InputStream> data = http.buildLoadData(new GlideUrl(model.address),
                                        width, height, options);
                                return new LoadData<>(new ObjectKey(PREFIX + model.address), data.fetcher);
                            }

                            @Override public boolean handles(@NonNull StationArtworkUrl model) {
                                return true;
                            }
                        };
                    }

                    @Override public void teardown() {}
                });
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StationArtworkUrl && address.equals(((StationArtworkUrl) other).address);
    }

    @Override
    public int hashCode() {
        return address.hashCode();
    }
}
