package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/**
 * A service outside of the station that keeps a list of the songs of many
 * stations.
 *
 * <p>Such a service knows the songs of a station even when the station
 * itself does not publish them. It may also follow another channel of the
 * same station, so the name of a track that it gives is only a hint until a
 * second, independent source names the same track at the same time.</p>
 *
 * <p>The interface is the whole contract of such a service, so that a new
 * service is one class and not a change in the search.</p>
 */
public interface ThirdPartyProvider {

    /**
     * The name of the service, for the log.
     *
     * @return the name of the service.
     */
    @NonNull
    String getName();

    /**
     * The places of the service that may hold the songs of the station.
     *
     * @param facts   what the app knows about the station
     * @param fetcher the reader of the documents
     * @return the places, empty when the service does not know the station.
     */
    @NonNull
    List<HttpUrl> placesFor(@NonNull StationFacts facts,
                            @NonNull MetadataSourceResolver.Fetcher fetcher);

    /**
     * A service that keeps the songs of many stations in a list of names,
     * and publishes that list in a file of addresses.
     *
     * <p>The list of the service names the stations by a short name. The
     * short name is compared with the name of the station, and the names that
     * have the same words name the same station.</p>
     */
    final class Sitemap implements ThirdPartyProvider {

        /** The address of the file of addresses of the service. */
        private final HttpUrl indexUrl;
        /** The name of the service. */
        private final String name;
        /** The words that end the address of the page of the songs. */
        private final String pageSuffix;

        /**
         * A service that publishes a list of its stations.
         *
         * @param name       the name of the service
         * @param indexUrl   the address of the file of addresses
         * @param pageSuffix the words that end the address of the page of the songs
         */
        public Sitemap(@NonNull String name, @NonNull HttpUrl indexUrl, @NonNull String pageSuffix) {
            this.name = name;
            this.indexUrl = indexUrl;
            this.pageSuffix = pageSuffix;
        }

        @NonNull
        @Override
        public String getName() {
            return name;
        }

        @NonNull
        @Override
        public List<HttpUrl> placesFor(@NonNull StationFacts facts,
                                       @NonNull MetadataSourceResolver.Fetcher fetcher) {
            List<HttpUrl> places = new ArrayList<>();
            if (facts.name.isEmpty()) {
                return places;
            }
            MetadataSourceResolver.SourceDocument index = fetcher.fetch(indexUrl);
            if (index == null) {
                return places;
            }
            Matcher matcher = Pattern.compile("<loc>\\s*([^<]+?)\\s*</loc>", Pattern.CASE_INSENSITIVE)
                    .matcher(index.body);
            while (matcher.find() && places.size() < 3) {
                String address = matcher.group(1).trim();
                if (!address.endsWith(pageSuffix)) {
                    continue;
                }
                String slug = slugOf(address);
                if (!StationSlugMatcher.matches(slug, facts.name)) {
                    continue;
                }
                HttpUrl url = HttpUrl.parse(address);
                if (url != null && DiscoverySecurity.allowedUrl(url)) {
                    places.add(url);
                }
            }
            return places;
        }

        /**
         * The short name of a station out of the address of its page.
         */
        private static String slugOf(String address) {
            String path = address;
            int slash = path.lastIndexOf('/');
            if (slash >= 0) {
                path = path.substring(0, slash);
            }
            slash = path.lastIndexOf('/');
            if (slash >= 0) {
                path = path.substring(slash + 1);
            }
            return path.toLowerCase(Locale.ROOT);
        }
    }

    /**
     * The name of a provider for the log.
     *
     * @param provider the provider
     * @return a short name in English.
     */
    @Nullable
    static String describe(ThirdPartyProvider provider) {
        return provider == null ? null : provider.getName().toLowerCase(Locale.ROOT);
    }
}
