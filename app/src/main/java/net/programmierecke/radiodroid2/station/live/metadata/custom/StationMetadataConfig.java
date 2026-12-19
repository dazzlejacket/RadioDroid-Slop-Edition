package net.programmierecke.radiodroid2.station.live.metadata.custom;

import android.content.Context;
import net.programmierecke.radiodroid2.utils.AppPreferences;
import org.json.JSONArray;
import org.json.JSONException;

public final class StationMetadataConfig {
    public enum Mode { AUTOMATIC, CUSTOM, SRM_ONLY }
    public enum Format { JSON, XML, TEXT }
    public static final String PREFIX = "station_metadata_config_";
    public static final StationMetadataConfig DEFAULT =
            new StationMetadataConfig(Mode.AUTOMATIC, Format.JSON, "", "artist", "title");

    public final Mode mode;
    public final Format format;
    public final String url;
    public final String artist;
    public final String title;
    public final String album, artwork, timestamp;

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title) {
        this(mode, format, url, artist, title, "", "", "");
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp) {
        this.mode = mode;
        this.format = format;
        this.url = url;
        this.artist = artist;
        this.title = title;
        this.album = album;
        this.artwork = artwork;
        this.timestamp = timestamp;
    }

    public static StationMetadataConfig load(Context context, String stationId) {
        String stored = AppPreferences.of(context).getString(PREFIX + stationId, null);
        if (stored == null) return DEFAULT;
        try {
            JSONArray fields = new JSONArray(stored);
            return new StationMetadataConfig(Mode.valueOf(fields.getString(0)),
                    Format.valueOf(fields.getString(1)), fields.getString(2),
                    fields.getString(3), fields.getString(4), fields.optString(5), fields.optString(6),
                    fields.optString(7));
        } catch (JSONException | IllegalArgumentException invalid) {
            return DEFAULT;
        }
    }

    public void save(Context context, String stationId) {
        String stored = new JSONArray().put(mode.name()).put(format.name())
                .put(url).put(artist).put(title).put(album).put(artwork).put(timestamp).toString();
        AppPreferences.of(context).edit().putString(PREFIX + stationId, stored).apply();
    }
}
