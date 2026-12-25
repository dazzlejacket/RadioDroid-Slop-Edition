package net.programmierecke.radiodroid2.archives.wfmu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to WFMU, the freeform station in Jersey City.
 *
 * <p>The station keeps the archive of every show itself, decades deep: the
 * directory of the shows, the MP3 archives of each show as a feed, and the
 * playlist of every broadcast. The audio is a plain MP3 on the servers of
 * the station, and the app streams it from there.</p>
 */
public final class WfmuClient {

    private static final String TAG = "WfmuArchive";

    private static final String SITE = "https://wfmu.org";

    /** The largest page the app accepts. */
    private static final long MAX_BODY_BYTES = 2L * 1024L * 1024L;

    private final OkHttpClient httpClient;

    public WfmuClient(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The outcome of one request. */
    public static final class Outcome<T> {
        public final boolean successful;
        @Nullable
        public final T value;
        @Nullable
        public final String errorMessage;

        private Outcome(boolean successful, @Nullable T value, @Nullable String errorMessage) {
            this.successful = successful;
            this.value = value;
            this.errorMessage = errorMessage;
        }

        static <T> Outcome<T> ok(@NonNull T value) {
            return new Outcome<>(true, value, null);
        }

        static <T> Outcome<T> failure(@Nullable String message) {
            return new Outcome<>(false, null, message);
        }
    }

    /** The directory of the shows of the station, with their hosts. */
    @NonNull
    public Outcome<java.util.List<WfmuHtml.Show>> showDirectory() {
        return getText(SITE + "/playlists/", body -> {
            java.util.List<WfmuHtml.Show> shows = WfmuHtml.parseShowDirectory(body);
            return shows.isEmpty() ? Outcome.failure("The directory of the shows could not be read.")
                    : Outcome.ok(shows);
        });
    }

    /** The episodes of one show, out of the feed of its MP3 archives. */
    @NonNull
    public Outcome<java.util.List<ArchiveEpisode>> episodes(@NonNull String showCode,
                                                            @Nullable String dj) {
        return getText(SITE + "/archivefeed/mp3/" + showCode + ".xml", body -> {
            java.util.List<ArchiveEpisode> episodes = WfmuHtml.parseArchivesFeed(body, dj);
            return episodes.isEmpty() ? Outcome.failure("The show has no archives in its feed.")
                    : Outcome.ok(episodes);
        });
    }

    /** The playlist of one broadcast, with the songs of that broadcast. */
    @NonNull
    public Outcome<WfmuHtml.Playlist> playlist(@NonNull String showId) {
        return getText(SITE + "/playlists/shows/" + showId, body -> {
            WfmuHtml.Playlist playlist = WfmuHtml.parsePlaylistPage(body);
            return Outcome.ok(playlist);
        });
    }

    /**
     * The address of the MP3 of one archive entry. The station hands out a
     * small playlist file that holds one address, and the address is what
     * the player plays.
     */
    @NonNull
    public Outcome<String> resolveAudio(@NonNull String listenM3uUrl) {
        return getText(listenM3uUrl, body -> {
            for (String line : body.split("\\n")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                    return Outcome.ok(trimmed);
                }
            }
            return Outcome.<String>failure("This broadcast cannot be played.");
        });
    }

    /** One GET of a page, with a reader of the body. */
    @NonNull
    private <T> Outcome<T> getText(@NonNull String address, @NonNull BodyReader<T> reader) {
        Request request = new Request.Builder()
                .url(address)
                .header("User-Agent", "RadioDroid/0.87 (Android archives; https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                AppLog.w(TAG, "WFMU answered with " + response.code() + " for " + address);
                return Outcome.failure("The archive of WFMU could not be read right now.");
            }
            byte[] bytes = readCapped(body.byteStream(), MAX_BODY_BYTES);
            if (bytes == null) {
                return Outcome.failure("The archive of WFMU could not be read right now.");
            }
            return reader.read(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException e) {
            AppLog.w(TAG, "WFMU could not be reached: " + e.getMessage());
            return Outcome.failure("WFMU could not be reached.");
        }
    }

    /** Reads a stream up to a bound; {@code null} when the stream is larger. */
    @Nullable
    private static byte[] readCapped(java.io.InputStream input, long maxBytes) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        long total = 0L;
        int read;
        while ((read = input.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            bytes.write(buffer, 0, read);
        }
        return bytes.toByteArray();
    }

    private interface BodyReader<T> {
        @NonNull
        Outcome<T> read(@NonNull String body);
    }
}
