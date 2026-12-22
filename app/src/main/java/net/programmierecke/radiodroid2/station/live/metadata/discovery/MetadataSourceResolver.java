package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import okhttp3.HttpUrl;

/**
 * Looks for the place where the name of the track of a station can be found.
 *
 * <p>The app does not keep a list of the stations that it knows. It looks,
 * in this order:</p>
 *
 * <ol>
 * <li>The place that was proven for this stream before, and kept on the
 * device.</li>
 * <li>A place that the app ships with, for the few stations whose source
 * cannot be found by the search itself.</li>
 * <li>The platform that carries the stream, when the platform names the
 * exact mount that the app listens to.</li>
 * <li>The site of the station itself, when the directory of the stations
 * gave that site. The site is read, and the places that may hold the songs
 * are found in its text. The site may point at the stream, and that is the
 * proof that the site belongs to the stream.</li>
 * <li>A service outside of the station that keeps a list of the songs of
 * many stations. Such a service may only hint at the name of a track,
 * because it may follow another channel of the same station.</li>
 * <li>The address that the user gave with their own hands.</li>
 * </ol>
 *
 * <p>The search is bounded. Only the site of the station itself is read, only
 * a few pages of it, and only the places that name songs. A stranger's page
 * is never read.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class MetadataSourceResolver {

    /** How many documents are read at most in one search. */
    public static final int MAX_DOCUMENTS = 10;

    /** How many places of the site are read at most in one round. */
    public static final int MAX_INNER_PLACES = 4;

    /** How many pages of the site are read at most besides the first one. */
    public static final int MAX_SONG_PAGES = 3;

    /**
     * A document that was read.
     */
    public static final class SourceDocument {
        /** The address the document was read from. */
        @NonNull
        public final HttpUrl url;
        /** The name of the kind of the document, for example "application/json". */
        @NonNull
        public final String contentType;
        /** The text of the document. */
        @NonNull
        public final String body;

        /**
         * A document that was read.
         *
         * @param url         the address the document was read from
         * @param contentType the name of the kind of the document
         * @param body        the text of the document
         */
        public SourceDocument(@NonNull HttpUrl url, @NonNull String contentType, @NonNull String body) {
            this.url = url;
            this.contentType = contentType;
            this.body = body;
        }
    }

    /**
     * The reader of the documents. The app gives its own reader, so that the
     * search can be checked in a unit test without a network.
     */
    public interface Fetcher {
        /**
         * Reads a document.
         *
         * @param url the address of the document
         * @return the document, or null when it could not be read.
         */
        @Nullable
        SourceDocument fetch(@NonNull HttpUrl url);
    }

    /**
     * Optional extension of {@link Fetcher} for providers that require a JSON POST request
     * (such as NPR Cadence widget endpoints).
     */
    public interface PostFetcher extends Fetcher {
        @Nullable
        SourceDocument postJson(@NonNull HttpUrl url, @NonNull String jsonBody);
    }

    /**
     * What the search found.
     */
    public static final class Resolution {
        /** The places that were read, for the log. */
        @NonNull
        public final List<SourceCandidate> tried;
        /** The track that the place that won named. */
        @Nullable
        public final DiscoveryTrack track;
        /** The place that won, may be null. */
        @Nullable
        public final SourceCandidate winner;
        /** Why the search ended the way it ended, for the log. */
        @NonNull
        public final String note;

        Resolution(List<SourceCandidate> tried, @Nullable DiscoveryTrack track,
                   @Nullable SourceCandidate winner, @NonNull String note) {
            this.tried = tried;
            this.track = track;
            this.winner = winner;
            this.note = note;
        }

        /**
         * Whether the search found the name of a track.
         *
         * @return true when a place with a track was found.
         */
        public boolean isUsable() {
            return track != null && winner != null;
        }
    }

    private MetadataSourceResolver() {
    }

    /**
     * Looks for the place where the name of the track of a station can be
     * found.
     *
     * @param facts      what the app knows about the station
     * @param registry   the places that the app ships with, may be null
     * @param manualId   the place that the user named, may be empty
     * @param remembered the place that was proven before, may be null
     * @param fetcher    the reader of the documents
     * @param now        the moment of the search
     * @return what the search found.
     */
    @NonNull
    public static Resolution resolve(@NonNull StationFacts facts,
                                     @Nullable DiscoveryRegistry registry,
                                     @NonNull String manualId,
                                     @Nullable SourceCandidate remembered,
                                     @NonNull Fetcher fetcher,
                                     long now) {
        List<SourceCandidate> tried = new ArrayList<>();
        HttpUrl stream = facts.streamUrl;
        if (stream == null) {
            return new Resolution(tried, null, null, "no-stream");
        }

        // The place that the user named comes first, and it is never overruled.
        if (!manualId.isEmpty()) {
            SourceCandidate manual = manualCandidate(manualId, stream);
            if (manual != null) {
                tried.add(manual);
                DiscoveryTrack track = read(manual, stream, "", fetcher, now);
                if (track != null) {
                    return new Resolution(tried, track, manual, "manual");
                }
            }
            return new Resolution(tried, null, null, "manual-not-found");
        }

        // The place that was proven before.
        if (remembered != null) {
            SourceCandidate candidate = remembered;
            String rememberedIdentity = "";
            boolean supersededByRegistry = false;
            if (registry != null) {
                DiscoveryRegistry.Entry byEndpoint = registry.findByEndpoint(candidate.url, candidate.kind);
                if (byEndpoint != null) {
                    rememberedIdentity = byEndpoint.identity;
                    if (candidate.config == null && byEndpoint.config != null) {
                        candidate = candidate.withConfig(byEndpoint.config);
                    }
                } else {
                    DiscoveryRegistry.Entry bundled = registry.find(facts, "");
                    if (bundled != null && bundled.kind.equals(candidate.kind)) {
                        supersededByRegistry = true;
                    }
                }
            }
            if (!supersededByRegistry) {
                tried.add(candidate);
                DiscoveryTrack track = read(candidate, stream, rememberedIdentity, fetcher, now);
                if (track != null) {
                    return new Resolution(tried, track, candidate, "remembered");
                }
            }
        }

        // A place that the app ships with.
        if (registry != null) {
            DiscoveryRegistry.Entry entry = registry.find(facts, "");
            if (entry != null) {
                SourceCandidate registered = new SourceCandidate(entry.endpoint, entry.kind,
                        MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                        "the address of the source is shipped with the app", entry.config);
                tried.add(registered);
                DiscoveryTrack track = read(registered, stream, entry.identity, fetcher, now);
                if (track != null) {
                    return new Resolution(tried, track, registered, "registered");
                }
            }
        }

        // The platform that carries the stream.
        Resolution platform = resolvePlatform(stream, fetcher, now, tried);
        if (platform.isUsable()) {
            return platform;
        }

        // The site of the station itself.
        Resolution station = resolveStationSite(facts, fetcher, now, tried);
        if (station.isUsable()) {
            return station;
        }

        // A service outside of the station.
        Resolution thirdParty = ThirdPartyProviderRegistry.resolve(facts, fetcher, now, tried);
        if (thirdParty.isUsable()) {
            return thirdParty;
        }

        return new Resolution(tried, null, null, "nothing-found");
    }

    /**
     * The place that the user named: either a place that the app ships with,
     * or an address that the user typed.
     */
    @Nullable
    private static SourceCandidate manualCandidate(String manualId, HttpUrl stream) {
        String text = manualId.trim();
        if (text.isEmpty()) {
            return null;
        }
        HttpUrl url = HttpUrl.parse(text);
        if (url == null || !DiscoverySecurity.allowedHost(url)) {
            return null;
        }
        return new SourceCandidate(url, "manual", MetadataSourceTier.MANUAL,
                MetadataIdentityProof.MANUAL, "the user gave the address of the source");
    }

    /**
     * Looks at the platform that carries the stream.
     */
    private static Resolution resolvePlatform(HttpUrl stream, Fetcher fetcher, long now,
                                              List<SourceCandidate> tried) {
        for (PlatformEndpointResolver.Endpoint endpoint : PlatformEndpointResolver.resolve(stream)) {
            SourceCandidate candidate = new SourceCandidate(endpoint.url, endpoint.kind,
                    MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                    "the platform names the mount of the stream");
            tried.add(candidate);
            DiscoveryTrack track = read(candidate, stream, "", fetcher, now);
            if (track != null) {
                return new Resolution(tried, track, candidate, "platform-mount");
            }
        }
        return new Resolution(tried, null, null, "no-platform-match");
    }

    /**
     * Looks at the site of the station itself.
     *
     * <p>The first page of the site is read, and the places that may hold the
     * songs are found in its text. Every place that is read is also looked at
     * for further places, so that a site that names its list in a second page
     * is found as well.</p>
     */
    private static Resolution resolveStationSite(StationFacts facts, Fetcher fetcher, long now,
                                                 List<SourceCandidate> tried) {
        HttpUrl home = facts.homePageUrl;
        if (home == null) {
            return new Resolution(tried, null, null, "no-home-page");
        }
        SourceDocument first = fetcher.fetch(home);
        if (first == null) {
            return new Resolution(tried, null, null, "no-home-page");
        }
        Set<String> visited = new LinkedHashSet<>();
        List<HttpUrl> queue = new ArrayList<>();
        queue.addAll(SiteLinkExtractor.songPlaces(first.body, first.url, MAX_SONG_PAGES));
        queue.addAll(SiteLinkExtractor.dataPlaces(first.body, first.url, MAX_INNER_PLACES));

        MetadataIdentityProof proof = SiteLinkExtractor.mentionsStream(first.body, facts.streamUrl)
                ? MetadataIdentityProof.STREAM_ECHO : MetadataIdentityProof.STATION_SELF;
        String evidence = proof == MetadataIdentityProof.STREAM_ECHO
                ? "the site of the station names the stream"
                : "the site of the station names the station";

        int documents = 1;
        int pages = 0;
        Resolution outdated = null;
        while (!queue.isEmpty() && documents < MAX_DOCUMENTS) {
            sort(queue, first.url);
            HttpUrl url = queue.remove(0);
            if (!visited.add(url.toString())) {
                continue;
            }
            SourceDocument document = fetcher.fetch(url);
            documents++;
            if (document == null) {
                continue;
            }
            if (SiteLinkExtractor.mentionsStream(document.body, facts.streamUrl)) {
                proof = MetadataIdentityProof.STREAM_ECHO;
                evidence = "the site of the station names the stream";
            }
            boolean isPage = !SiteLinkExtractor.mentionsData(url);
            if (isPage) {
                pages++;
                if (pages > MAX_SONG_PAGES) {
                    continue;
                }
            }
            SourceCandidate candidate = new SourceCandidate(url,
                    isPage ? "station-page" : "station-json",
                    isPage ? MetadataSourceTier.STATION_PAGE : MetadataSourceTier.STATION_API,
                    proof, evidence);
            tried.add(candidate);

            DiscoveryTrack track = readGeneric(candidate, document, now);
            if (track != null && track.fresh(now)) {
                return new Resolution(tried, track, candidate, "station-site");
            }
            if (track != null && outdated == null) {
                // The place names a song that is not the one that plays now.
                // The walk goes on, and the place is kept as a fallback, so
                // that the association with the station is remembered.
                outdated = new Resolution(tried, track, candidate, "station-site-outdated");
            }
            // The page may name the place that holds the list.
            for (HttpUrl inner : SiteLinkExtractor.dataPlaces(document.body, document.url, MAX_INNER_PLACES)) {
                if (!visited.contains(inner.toString())) {
                    queue.add(inner);
                }
            }
        }
        return outdated != null ? outdated : new Resolution(tried, null, null, "no-station-source");
    }

    /**
     * Puts the places that are still to be read in the order of how likely
     * they are to name the songs.
     */
    private static void sort(List<HttpUrl> queue, final HttpUrl base) {
        Collections.sort(queue, new Comparator<HttpUrl>() {
            @Override
            public int compare(HttpUrl left, HttpUrl right) {
                return SiteLinkExtractor.scoreOf(right, base) - SiteLinkExtractor.scoreOf(left, base);
            }
        });
    }

    /**
     * Reads a place of the platform of a stream.
     */
    @Nullable
    private static DiscoveryTrack read(SourceCandidate candidate, HttpUrl stream, String identity,
                                        Fetcher fetcher, long now) {
        SourceDocument document;
        if ("npr-cadence".equals(candidate.kind) && fetcher instanceof PostFetcher) {
            document = ((PostFetcher) fetcher).postJson(candidate.url, "{}");
        } else {
            document = fetcher.fetch(candidate.url);
        }
        if (document == null) {
            return null;
        }
        if ("manual".equals(candidate.kind)) {
            return readGeneric(candidate, document, now);
        }
        DiscoveryTrack track = DiscoveryParsers.parse(candidate.kind, document.contentType,
                document.body, stream, identity, now, candidate.config);
        if (track == null) {
            return null;
        }
        if ("shoutcast-json".equals(candidate.kind)) {
            track = shoutcastHistory(candidate, document, stream, fetcher, now);
            if (track == null) {
                return null;
            }
        }
        return track.withSource(candidate.tier, candidate.proof, track.stamp)
                .withBindingKey(candidate.getKey());
    }

    /**
     * The list of the songs that a SHOUTcast server keeps.
     *
     * <p>The server names the song that plays now in its statistics, but it
     * keeps the time of every song in a second place. The two are read
     * together, so that the time of the song comes from the list.</p>
     */
    @Nullable
    private static DiscoveryTrack shoutcastHistory(SourceCandidate candidate, SourceDocument document,
                                                    HttpUrl stream, Fetcher fetcher, long now) {
        try {
            org.json.JSONObject bound = ShoutcastJsonParser.match(document.body, stream);
            HttpUrl historyUrl = candidate.url.newBuilder().encodedPath("/played")
                    .query("sid=" + bound.getInt("id") + "&type=json").build();
            SourceDocument history = fetcher.fetch(historyUrl);
            if (history == null || !history.contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
                return null;
            }
            DiscoveryTrack track = ShoutcastJsonParser.history(document.body, history.body, stream);
            return (track == null || !track.fresh(now)) ? null : track;
        } catch (Exception malformedHistory) {
            return null;
        }
    }

    /**
     * Reads a place of the site of a station, or of a service outside of it.
     */
    @Nullable
    static DiscoveryTrack readGeneric(SourceCandidate candidate, SourceDocument document, long now) {
        List<DiscoveredSong> songs = GenericSongParser.parse(document.body, now);
        if (songs.isEmpty()) {
            return null;
        }
        DiscoveredSong current = songs.get(0);
        for (DiscoveredSong song : songs) {
            if (song.live) {
                current = song;
                break;
            }
        }
        if (!current.isUsable()) {
            return null;
        }
        long stamp = current.hasStart() ? current.startMillis : 0;
        long deadline = current.hasStart() ? current.startMillis + DiscoveryTrack.CURRENT_SONG_LEASE_MS : 0;
        DiscoveryTrack track = new DiscoveryTrack(current.artist, current.title, stamp, false, deadline);
        return track.withSource(candidate.tier, candidate.proof, stamp)
                .withBindingKey(candidate.getKey());
    }
}
