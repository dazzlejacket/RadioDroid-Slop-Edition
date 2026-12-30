package net.programmierecke.radiodroid2.archives.ia;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to the Internet Archive.
 *
 * <p>The archive keeps millions of captured radio hours, concerts and
 * airchecks. Its two public interfaces — the search of the collections and
 * the metadata of one item — are enough to browse, to read the description
 * of a broadcast and to play it. A recording that the archive marks as
 * stream-only is streamed from the servers of the archive and never saved:
 * the app offers no download of it.</p>
 */
public final class InternetArchiveClient {

    private static final String TAG = "InternetArchive";

    /** How many episodes one page of a browse holds. */
    public static final int ROWS_PER_PAGE = 25;

    /** The largest answer the app accepts. */
    private static final long MAX_BODY_BYTES = 4L * 1024L * 1024L;

    private static final long MAX_SEARCH_RESULTS = 10_000L;

    private final OkHttpClient httpClient;

    public InternetArchiveClient(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The outcome of one request. */
    public static final class Outcome<T> {
        public final boolean successful;
        public final int statusCode;
        @Nullable
        public final T value;
        @Nullable
        public final String errorMessage;

        private Outcome(boolean successful, int statusCode, @Nullable T value,
                        @Nullable String errorMessage) {
            this.successful = successful;
            this.statusCode = statusCode;
            this.value = value;
            this.errorMessage = errorMessage;
        }

        static <T> Outcome<T> ok(@NonNull T value) {
            return new Outcome<>(true, 200, value, null);
        }

        static <T> Outcome<T> failure(int statusCode, @Nullable String message) {
            return new Outcome<>(false, statusCode, null, message);
        }
    }

    /**
     * Searches the audio of the Internet Archive.
     *
     * @param query    the query of the archive, for example
     *                 {@code collection:(Radio-KALX-90-7-FM)}
     * @param yearFrom the first year of the browse, or {@code null}
     * @param yearTo   the last year of the browse, or {@code null}
     * @param page     the page, starting at 1
     * @param sort     the field to sort by, for example {@code year desc},
     *                 or {@code null} for the default order
     * @param station  the name of the station that is browsed
     */
    @NonNull
    public Outcome<InternetArchiveJson.SearchAnswer> search(@NonNull String query,
                                                             @Nullable Integer yearFrom,
                                                             @Nullable Integer yearTo,
                                                             int page, @Nullable String sort,
                                                             @NonNull String station) {
        HttpUrl.Builder url = HttpUrl.get("https://archive.org/advancedsearch.php").newBuilder()
                .addQueryParameter("q", withAudioAndYears(query, yearFrom, yearTo))
                .addQueryParameter("output", "json")
                .addQueryParameter("rows", String.valueOf(ROWS_PER_PAGE))
                .addQueryParameter("page", String.valueOf(Math.max(1, page)));
        url.addQueryParameter("fl[]", "identifier");
        url.addQueryParameter("fl[]", "title");
        url.addQueryParameter("fl[]", "date");
        url.addQueryParameter("fl[]", "year");
        url.addQueryParameter("fl[]", "description");
        url.addQueryParameter("fl[]", "collection");
        if (sort != null && !sort.trim().isEmpty()) {
            url.addQueryParameter("sort[]", sort.trim());
        }
        return get(url.build(), body -> {
            InternetArchiveJson.SearchAnswer answer =
                    InternetArchiveJson.parseSearch(body, station);
            return answer != null ? Outcome.ok(answer)
                    : Outcome.<InternetArchiveJson.SearchAnswer>failure(0, "The answer of the search could not be read.");
        });
    }

    /** Reads one item of the archive, with the address of its audio. */
    @NonNull
    public Outcome<ArchiveEpisode> item(@NonNull String identifier, @NonNull String station) {
        Outcome<InternetArchiveJson.ItemWithTracks> full = itemWithTracks(identifier, station);
        if (full.successful && full.value != null) {
            return Outcome.ok(full.value.episode);
        }
        return Outcome.failure(full.statusCode, full.errorMessage);
    }

    /** Reads one item of the archive together with its ordered audio tracks when multi-file. */
    @NonNull
    public Outcome<InternetArchiveJson.ItemWithTracks> itemWithTracks(@NonNull String identifier,
                                                                      @NonNull String station) {
        HttpUrl url = HttpUrl.get("https://archive.org/metadata/" + identifier).newBuilder().build();
        return get(url, body -> {
            InternetArchiveJson.ItemWithTracks item =
                    InternetArchiveJson.parseItemWithTracks(body, station);
            return item != null ? Outcome.ok(item)
                    : Outcome.<InternetArchiveJson.ItemWithTracks>failure(0, "This recording cannot be played.");
        });
    }

    /**
     * A random page of a query — the "vintage discovery" of the Archives
     * screen. The archive has no endpoint for a random item, so the app
     * picks a page at random out of the pages that the query has.
     */
    @NonNull
    public Outcome<InternetArchiveJson.SearchAnswer> random(@NonNull String query,
                                                            @NonNull String station,
                                                            long seed) {
        Outcome<InternetArchiveJson.SearchAnswer> first = search(query, null, null, 1, null, station);
        if (!first.successful || first.value == null) {
            return first;
        }
        long pages = (first.value.numFound + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE;
        if (pages <= 1L) {
            return first;
        }
        long page = randomPage(first.value.numFound, ROWS_PER_PAGE, seed);
        if (page == 1L) {
            return first;
        }
        Outcome<InternetArchiveJson.SearchAnswer> chosen =
                search(query, null, null, (int) Math.min(page, Integer.MAX_VALUE), null, station);
        return chosen.successful ? chosen : first;
    }

    static long randomPage(long numFound, int rowsPerPage, long seed) {
        if (numFound <= 0L || rowsPerPage <= 0) {
            return 1L;
        }
        long pages = (numFound + rowsPerPage - 1L) / rowsPerPage;
        long reachablePages = Math.max(1L, MAX_SEARCH_RESULTS / rowsPerPage);
        long boundedPages = Math.min(pages, reachablePages);
        long modulo = seed % boundedPages;
        if (modulo < 0L) {
            modulo += boundedPages;
        }
        return 1L + modulo;
    }

    /** Puts the kind and the years around the query of the user. */
    @NonNull
    static String withAudioAndYears(@NonNull String query,
                                            @Nullable Integer yearFrom,
                                            @Nullable Integer yearTo) {
        StringBuilder builder = new StringBuilder("(").append(query).append(")");
        if (yearFrom != null || yearTo != null) {
            int from = yearFrom != null ? yearFrom : 1900;
            int to = yearTo != null ? yearTo : 2030;
            builder.append(" AND year:[").append(from).append(" TO ").append(to).append("]");
        }
        builder.append(" AND (mediatype:(audio) OR mediatype:(etree))");
        return builder.toString();
    }

    /** One GET with a reader of the body. */
    @NonNull
    private <T> Outcome<T> get(@NonNull HttpUrl url, @NonNull BodyReader<T> reader) {
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RadioDroid/0.87 (Android archives; https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                AppLog.w(TAG, "The archive answered with " + response.code() + ".");
                return Outcome.failure(response.code(), "The Internet Archive could not be read right now.");
            }
            String text = readCapped(body.byteStream(), MAX_BODY_BYTES);
            if (text == null) {
                return Outcome.failure(0, "The Internet Archive could not be read right now.");
            }
            return reader.read(text);
        } catch (IOException e) {
            AppLog.w(TAG, "The Internet Archive could not be reached: " + e.getMessage());
            return Outcome.failure(0, "The Internet Archive could not be reached.");
        }
    }

    /** Reads a stream up to a bound; {@code null} when the stream is larger. */
    @Nullable
    private static String readCapped(@NonNull InputStream input, long maxBytes) throws IOException {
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
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    private interface BodyReader<T> {
        @NonNull
        Outcome<T> read(@NonNull String body);
    }
}
