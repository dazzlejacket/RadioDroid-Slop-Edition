package net.programmierecke.radiodroid2.station.live.metadata.custom;

import android.content.Context;
import net.programmierecke.radiodroid2.utils.AppPreferences;
import org.json.JSONArray;
import org.json.JSONException;

public final class StationMetadataConfig {
    public enum Mode { AUTOMATIC, CUSTOM, SRM_ONLY }
    public enum Format { JSON, XML, TEXT }
    public static final String PREFIX = "station_metadata_config_";
    public static final int DEFAULT_REFRESH_SECONDS = 60;
    public static final int MIN_REFRESH_SECONDS = 15;
    public static final int MAX_REFRESH_SECONDS = 360;
    public static final int DEFAULT_MAX_AGE_SECONDS = 90;
    public static final int SAME = 0;
    public static final StationMetadataConfig DEFAULT =
            new StationMetadataConfig(Mode.AUTOMATIC, Format.JSON, "", "artist", "title");

    public final Mode mode;
    public final Format format;
    public final String url;
    public final String artist;
    public final String title;
    public final String album, artwork, timestamp;
    public final int refreshSeconds, maxAgeSeconds;
    public final boolean scrobbleEnabled;
    public final TrackFormatRule.Format trackFormat;
    public final String trackSeparator;
    public final String stripText;

    public static boolean scrobblingAllowed(StationMetadataConfig config) {
        return config == null || config.scrobbleEnabled;
    }

    public boolean hasSimpleTrackRule() {
        return trackFormat != TrackFormatRule.Format.AUTO
                || !trackSeparator.isEmpty()
                || !stripText.isEmpty();
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title) {
        this(mode, format, url, artist, title, "", "", "", DEFAULT_REFRESH_SECONDS,
                DEFAULT_MAX_AGE_SECONDS);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                DEFAULT_REFRESH_SECONDS, DEFAULT_MAX_AGE_SECONDS);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                refreshSeconds, maxAgeSeconds, true);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds, boolean scrobbleEnabled) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                refreshSeconds, maxAgeSeconds, scrobbleEnabled,
                TrackFormatRule.Format.AUTO, "", "");
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds, boolean scrobbleEnabled,
                                 TrackFormatRule.Format trackFormat, String trackSeparator,
                                 String stripText) {
        this.mode = mode == null ? Mode.AUTOMATIC : mode;
        this.format = format == null ? Format.JSON : format;
        this.url = url == null ? "" : url.trim();
        this.artist = artist == null ? "" : artist;
        this.title = title == null ? "" : title;
        this.album = album == null ? "" : album;
        this.artwork = artwork == null ? "" : artwork;
        this.timestamp = timestamp == null ? "" : timestamp;
        this.refreshSeconds = Math.max(MIN_REFRESH_SECONDS,
                Math.min(MAX_REFRESH_SECONDS, refreshSeconds > 0 ? refreshSeconds
                        : DEFAULT_REFRESH_SECONDS));
        int fallbackAge = Math.max(DEFAULT_MAX_AGE_SECONDS, this.refreshSeconds * 3);
        int age = maxAgeSeconds > 0 ? maxAgeSeconds : fallbackAge;
        this.maxAgeSeconds = Math.max(this.refreshSeconds, Math.min(360, age));
        this.scrobbleEnabled = scrobbleEnabled;
        this.trackFormat = trackFormat == null ? TrackFormatRule.Format.AUTO : trackFormat;
        this.trackSeparator = trackSeparator == null ? "" : trackSeparator;
        this.stripText = stripText == null ? "" : stripText.trim();
    }

    public static StationMetadataConfig load(Context context, String stationId) {
        String stored = AppPreferences.of(context).getString(PREFIX + stationId, null);
        if (stored == null) return DEFAULT;
        try {
            return fromStoredJson(stored);
        } catch (JSONException | IllegalArgumentException invalid) {
            return DEFAULT;
        }
    }

    static StationMetadataConfig fromStoredJson(String stored) throws JSONException {
        JSONArray fields = new JSONArray(stored);
        int refresh = fields.optInt(8, DEFAULT_REFRESH_SECONDS);
        int maxAge = fields.optInt(9, DEFAULT_MAX_AGE_SECONDS);
        boolean scrobble = fields.optBoolean(10, true);
        TrackFormatRule.Format tf = TrackFormatRule.Format.AUTO;
        String tfRaw = fields.optString(11, "");
        if (!tfRaw.isEmpty()) {
            try {
                tf = TrackFormatRule.Format.valueOf(tfRaw);
            } catch (IllegalArgumentException ignored) {
                tf = TrackFormatRule.Format.AUTO;
            }
        }
        String sep = fields.optString(12, "");
        String strip = fields.optString(13, "");
        return new StationMetadataConfig(Mode.valueOf(fields.getString(0)),
                Format.valueOf(fields.getString(1)), fields.getString(2),
                fields.getString(3), fields.getString(4), fields.optString(5), fields.optString(6),
                fields.optString(7), refresh, maxAge, scrobble, tf, sep, strip);
    }

    String toStoredJson() {
        return new JSONArray().put(mode.name()).put(format.name())
                .put(url).put(artist).put(title).put(album).put(artwork).put(timestamp)
                .put(refreshSeconds).put(maxAgeSeconds).put(scrobbleEnabled)
                .put(trackFormat.name()).put(trackSeparator).put(stripText).toString();
    }

    public void save(Context context, String stationId) {
        AppPreferences.of(context).edit().putString(PREFIX + stationId, toStoredJson()).apply();
    }
}
