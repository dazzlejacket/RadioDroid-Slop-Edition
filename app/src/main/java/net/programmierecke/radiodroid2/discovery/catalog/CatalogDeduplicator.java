package net.programmierecke.radiodroid2.discovery.catalog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Intelligent deduplication across Radio Browser, local imported/manual
 * stations, and all additional catalog providers.
 *
 * <p>Deduplicates by canonicalized stream URL first (ignoring http/https
 * scheme differences, default ports, and trailing slashes) and secondarily by
 * normalized station name + network/host when two entries point to mirrors of
 * the exact same channel. When duplicates collide, the richer entry is kept
 * while preserving the user's saved/imported station identity.</p>
 */
public final class CatalogDeduplicator {

    public static final class DedupeResult<T> {
        @NonNull public final List<T> items;
        public final int totalInput;
        public final int duplicatesRemoved;

        public DedupeResult(@NonNull List<T> items, int totalInput, int duplicatesRemoved) {
            this.items = items;
            this.totalInput = totalInput;
            this.duplicatesRemoved = duplicatesRemoved;
        }
    }

    private CatalogDeduplicator() {
    }

    /**
     * Deduplicates a list of {@link CatalogStation}s, keeping the higher
     * metadata-quality entry whenever two entries share the same canonical
     * stream URL or identical (networkId + normalized name).
     */
    @NonNull
    public static DedupeResult<CatalogStation> deduplicateCatalog(@NonNull List<CatalogStation> input) {
        Map<String, CatalogStation> byUrl = new LinkedHashMap<>();
        Map<String, String> nameKeyToUrlKey = new LinkedHashMap<>();
        int duplicates = 0;

        for (CatalogStation station : input) {
            if (station == null || station.streamUrl.isEmpty() || station.name.isEmpty()) {
                continue;
            }
            String urlKey = canonicalStreamUrl(station.streamUrl);
            String nameKey = station.networkId.toLowerCase(Locale.ROOT) + "|" + normalizeName(station.name);

            String existingKey = null;
            if (byUrl.containsKey(urlKey)) {
                existingKey = urlKey;
            } else if (!nameKey.endsWith("|") && nameKeyToUrlKey.containsKey(nameKey)) {
                existingKey = nameKeyToUrlKey.get(nameKey);
            }

            if (existingKey != null) {
                duplicates++;
                CatalogStation existing = byUrl.get(existingKey);
                if (existing != null && station.metadataScore() > existing.metadataScore()) {
                    byUrl.put(existingKey, station);
                }
            } else {
                byUrl.put(urlKey, station);
                if (!nameKey.endsWith("|")) {
                    nameKeyToUrlKey.put(nameKey, urlKey);
                }
            }
        }
        return new DedupeResult<>(new ArrayList<>(byUrl.values()), input.size(), duplicates);
    }

    /**
     * Merges primary stations (e.g. Radio Browser + imported/manual stations)
     * with discovered catalog stations, preserving primary station order and
     * removing duplicates by canonical stream URL or exact normalized name+host.
     */
    @NonNull
    public static DedupeResult<DataRadioStation> mergeWithExisting(
            @NonNull List<DataRadioStation> primary,
            @NonNull List<CatalogStation> catalogMatches) {
        List<DataRadioStation> merged = new ArrayList<>();
        Map<String, Integer> seenUrls = new LinkedHashMap<>();
        Map<String, Integer> seenNameHost = new LinkedHashMap<>();
        int duplicates = 0;

        for (DataRadioStation st : primary) {
            if (st == null) continue;
            String urlKey = canonicalStreamUrl(st.StreamUrl);
            String nhKey = nameHostKey(st.Name, st.StreamUrl);
            if (!urlKey.isEmpty() && seenUrls.containsKey(urlKey)) {
                duplicates++;
                continue;
            }
            int idx = merged.size();
            merged.add(st);
            if (!urlKey.isEmpty()) seenUrls.put(urlKey, idx);
            if (!nhKey.isEmpty()) seenNameHost.put(nhKey, idx);
        }

        for (CatalogStation cat : catalogMatches) {
            if (cat == null) continue;
            String urlKey = canonicalStreamUrl(cat.streamUrl);
            String nhKey = nameHostKey(cat.name, cat.streamUrl);
            if ((!urlKey.isEmpty() && seenUrls.containsKey(urlKey))
                    || (!nhKey.isEmpty() && seenNameHost.containsKey(nhKey))) {
                duplicates++;
                // Enrich missing icon on existing Radio Browser station if catalog has one.
                Integer idx = !urlKey.isEmpty() ? seenUrls.get(urlKey) : seenNameHost.get(nhKey);
                if (idx != null && idx >= 0 && idx < merged.size()) {
                    DataRadioStation existing = merged.get(idx);
                    if ((existing.IconUrl == null || existing.IconUrl.trim().isEmpty())
                            && !cat.iconUrl.isEmpty()) {
                        existing.IconUrl = cat.iconUrl;
                    }
                }
                continue;
            }
            DataRadioStation converted = cat.toDataRadioStation();
            int idx = merged.size();
            merged.add(converted);
            if (!urlKey.isEmpty()) seenUrls.put(urlKey, idx);
            if (!nhKey.isEmpty()) seenNameHost.put(nhKey, idx);
        }

        return new DedupeResult<>(merged, primary.size() + catalogMatches.size(), duplicates);
    }

    @NonNull
    public static String canonicalStreamUrl(@Nullable String rawUrl) {
        if (rawUrl == null) {
            return "";
        }
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost();
            if (host == null) {
                return trimmed.toLowerCase(Locale.ROOT);
            }
            host = host.toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            String portPart = (port <= 0 || port == 80 || port == 443) ? "" : ":" + port;
            String path = uri.getPath();
            if (path == null) {
                path = "";
            }
            while (path.endsWith("/") && path.length() > 1) {
                path = path.substring(0, path.length() - 1);
            }
            return host + portPart + path.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.startsWith("https://")) lower = lower.substring(8);
            else if (lower.startsWith("http://")) lower = lower.substring(7);
            while (lower.endsWith("/") && lower.length() > 1) {
                lower = lower.substring(0, lower.length() - 1);
            }
            return lower;
        }
    }

    @NonNull
    public static String normalizeName(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.toLowerCase(Locale.ROOT)
                .replace('\u2019', '\'')
                .replace("&", " and ")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        return s;
    }

    @NonNull
    private static String nameHostKey(@Nullable String name, @Nullable String url) {
        String normName = normalizeName(name);
        if (normName.isEmpty()) return "";
        String host = extractHost(url);
        return host.isEmpty() ? "" : normName + "@" + host;
    }

    @NonNull
    private static String extractHost(@Nullable String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
        try {
            URI uri = URI.create(rawUrl.trim());
            String host = uri.getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            return "";
        }
    }
}
