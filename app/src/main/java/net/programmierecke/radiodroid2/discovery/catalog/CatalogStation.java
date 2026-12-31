package net.programmierecke.radiodroid2.discovery.catalog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * A radio station supplied by a scalable catalog discovery provider
 * (such as YouRadio, YouRadio Music Vault, Radio BOB!, Miled Music,
 * SomaFM, Radio Paradise, NTS Radio, or laut.fm).
 *
 * <p>Plain Java with zero Android dependencies so every provider parser,
 * search query, cache round-trip, and deduplication rule can be unit tested
 * directly.</p>
 */
public final class CatalogStation {

    @NonNull public final String id;
    @NonNull public final String providerId;
    @NonNull public final String networkId;
    @NonNull public final String networkName;
    @NonNull public final String collectionId;
    @NonNull public final String collectionName;
    @NonNull public final String name;
    @NonNull public final String streamUrl;
    @NonNull public final String homePageUrl;
    @NonNull public final String iconUrl;
    @NonNull public final String artist;
    @NonNull public final String decade;
    @NonNull public final String tags;
    @NonNull public final String country;
    @NonNull public final String countryCode;
    @NonNull public final String language;
    @NonNull public final String codec;
    public final int bitrate;
    public final boolean hls;
    @NonNull public final String description;

    public CatalogStation(@NonNull String id,
                          @NonNull String providerId,
                          @NonNull String networkId,
                          @NonNull String networkName,
                          @NonNull String collectionId,
                          @NonNull String collectionName,
                          @NonNull String name,
                          @NonNull String streamUrl,
                          @NonNull String homePageUrl,
                          @NonNull String iconUrl,
                          @NonNull String artist,
                          @NonNull String decade,
                          @NonNull String tags,
                          @NonNull String country,
                          @NonNull String countryCode,
                          @NonNull String language,
                          @NonNull String codec,
                          int bitrate,
                          boolean hls,
                          @NonNull String description) {
        this.id = safe(id);
        this.providerId = safe(providerId);
        this.networkId = safe(networkId);
        this.networkName = safe(networkName);
        this.collectionId = safe(collectionId);
        this.collectionName = safe(collectionName);
        this.name = safe(name);
        this.streamUrl = safe(streamUrl);
        this.homePageUrl = safe(homePageUrl);
        this.iconUrl = safe(iconUrl);
        this.artist = safe(artist);
        this.decade = safe(decade);
        this.tags = safe(tags);
        this.country = safe(country);
        this.countryCode = safe(countryCode).toUpperCase(Locale.ROOT);
        this.language = safe(language).toLowerCase(Locale.ROOT);
        this.codec = safe(codec).toUpperCase(Locale.ROOT);
        this.bitrate = Math.max(0, bitrate);
        this.hls = hls;
        this.description = safe(description);
    }

    /** Deterministic UUID v3 derived from provider + stable id/stream URL. */
    @NonNull
    public static String stableUuid(@NonNull String providerId, @NonNull String key) {
        String seed = "radiodroid:catalog:" + safe(providerId) + ":" + safe(key);
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * Converts this catalog station into a {@link DataRadioStation} that plays
     * directly without requiring a Radio Browser server lookup.
     */
    @NonNull
    public DataRadioStation toDataRadioStation() {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = id.isEmpty() ? stableUuid(providerId, streamUrl) : id;
        station.Name = name;
        station.StreamUrl = streamUrl;
        station.playableUrl = streamUrl;
        station.HomePageUrl = homePageUrl;
        station.IconUrl = iconUrl;
        station.Country = country;
        station.CountryCode = countryCode;
        station.Language = language;
        station.TagsAll = tags;
        station.Codec = codec;
        station.Bitrate = bitrate;
        station.Hls = hls;
        station.Working = true;
        station.Group = collectionName.isEmpty() ? networkName : collectionName;
        // Mark as non-Radio-Browser so PlayStationTask plays streamUrl directly
        // instead of querying Radio Browser's /json/url/{uuid} endpoint.
        station.setImported(true);
        return station;
    }

    @NonNull
    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("providerId", providerId);
        obj.put("networkId", networkId);
        obj.put("networkName", networkName);
        obj.put("collectionId", collectionId);
        obj.put("collectionName", collectionName);
        obj.put("name", name);
        obj.put("streamUrl", streamUrl);
        obj.put("homePageUrl", homePageUrl);
        obj.put("iconUrl", iconUrl);
        obj.put("artist", artist);
        obj.put("decade", decade);
        obj.put("tags", tags);
        obj.put("country", country);
        obj.put("countryCode", countryCode);
        obj.put("language", language);
        obj.put("codec", codec);
        obj.put("bitrate", bitrate);
        obj.put("hls", hls);
        obj.put("description", description);
        return obj;
    }

    @Nullable
    public static CatalogStation fromJson(@Nullable JSONObject obj) {
        if (obj == null) {
            return null;
        }
        String name = obj.optString("name", "").trim();
        String streamUrl = obj.optString("streamUrl", "").trim();
        if (name.isEmpty() || streamUrl.isEmpty()) {
            return null;
        }
        String providerId = obj.optString("providerId", "").trim();
        String id = obj.optString("id", "").trim();
        if (id.isEmpty()) {
            id = stableUuid(providerId, streamUrl);
        }
        return new CatalogStation(
                id,
                providerId,
                obj.optString("networkId", providerId),
                obj.optString("networkName", ""),
                obj.optString("collectionId", ""),
                obj.optString("collectionName", ""),
                name,
                streamUrl,
                obj.optString("homePageUrl", ""),
                obj.optString("iconUrl", ""),
                obj.optString("artist", ""),
                obj.optString("decade", ""),
                obj.optString("tags", ""),
                obj.optString("country", ""),
                obj.optString("countryCode", ""),
                obj.optString("language", ""),
                obj.optString("codec", ""),
                obj.optInt("bitrate", 0),
                obj.optBoolean("hls", false),
                obj.optString("description", "")
        );
    }

    /** Quality score used by {@link CatalogDeduplicator} when merging duplicates. */
    public int metadataScore() {
        int score = 0;
        if (!iconUrl.isEmpty()) score += 20;
        if (!homePageUrl.isEmpty()) score += 10;
        if (!tags.isEmpty()) score += 10;
        if (!countryCode.isEmpty()) score += 5;
        if (!artist.isEmpty()) score += 5;
        if (!decade.isEmpty()) score += 5;
        if (bitrate >= 192) score += 15;
        else if (bitrate >= 128) score += 10;
        else if (bitrate > 0) score += 5;
        if ("FLAC".equalsIgnoreCase(codec)) score += 15;
        if (streamUrl.startsWith("https://")) score += 5;
        return score;
    }

    @NonNull
    private static String safe(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
