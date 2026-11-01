package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.HttpUrl;

/**
 * The services outside of the stations that the app may ask.
 *
 * <p>A service of this kind keeps the names of the songs of many stations.
 * The app does not tell the service which station it is listening to: it
 * reads the list that the service publishes for everybody, it looks for the
 * station in that list, and it reads the page of that station. The service
 * learns that somebody read a page, and nothing more.</p>
 *
 * <p>The names of the services are the only thing that is written down here.
 * A new service is one line, and the search does not change.</p>
 */
public final class ThirdPartyProviderRegistry {

    /** The service that keeps the songs of the Mexican stations. */
    private static final ThirdPartyProvider MYRADIOENVIVO = new ThirdPartyProvider.Sitemap(
            "myradioenvivo", HttpUrl.parse("https://myradioenvivo.mx/sitemap.xml"), "/listas");

    /** The services that the app may ask. */
    private static final List<ThirdPartyProvider> PROVIDERS =
            Collections.unmodifiableList(new ArrayList<>(Collections.singletonList(MYRADIOENVIVO)));

    private ThirdPartyProviderRegistry() {
    }

    /**
     * Looks at the services outside of the stations.
     *
     * @param facts   what the app knows about the station
     * @param fetcher the reader of the documents
     * @param now     the moment of the search
     * @param tried   the places that were read, for the log
     * @return what the services know, or an empty result.
     */
    @NonNull
    public static MetadataSourceResolver.Resolution resolve(@NonNull StationFacts facts,
                                                            @NonNull MetadataSourceResolver.Fetcher fetcher,
                                                            long now,
                                                            @NonNull List<SourceCandidate> tried) {
        for (ThirdPartyProvider provider : PROVIDERS) {
            List<HttpUrl> places = provider.placesFor(facts, fetcher);
            for (HttpUrl place : places) {
                MetadataSourceResolver.SourceDocument document = fetcher.fetch(place);
                if (document == null) {
                    continue;
                }
                SourceCandidate candidate = new SourceCandidate(place, "third-party",
                        MetadataSourceTier.THIRD_PARTY, MetadataIdentityProof.THIRD_PARTY_NAME,
                        "the service names the station by a name that resembles its name");
                tried.add(candidate);
                DiscoveryTrack track = MetadataSourceResolver.readGeneric(candidate, document, now);
                if (track != null) {
                    return new MetadataSourceResolver.Resolution(tried, track, candidate,
                            "third-party:" + provider.getName());
                }
            }
        }
        return new MetadataSourceResolver.Resolution(tried, null, null, "no-third-party-match");
    }

    /**
     * The names of the services, for the log.
     *
     * @return the names of the services.
     */
    @NonNull
    public static List<String> names() {
        List<String> names = new ArrayList<>();
        for (ThirdPartyProvider provider : PROVIDERS) {
            names.add(provider.getName());
        }
        return names;
    }

    /**
     * The service with that name.
     *
     * @param name the name of the service
     * @return the service, or null when there is none.
     */
    @Nullable
    public static ThirdPartyProvider byName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        for (ThirdPartyProvider provider : PROVIDERS) {
            if (provider.getName().equalsIgnoreCase(name.trim())) {
                return provider;
            }
        }
        return null;
    }
}
