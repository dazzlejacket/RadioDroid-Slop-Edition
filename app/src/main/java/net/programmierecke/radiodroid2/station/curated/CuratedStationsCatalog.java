package net.programmierecke.radiodroid2.station.curated;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Parses the bundled {@code assets/curated_stations.json} catalog into
 * {@link DataRadioStation} records.
 *
 * <p>Plain Java without Android dependencies so the bundled catalog and UUID
 * determinism are verified in unit tests.</p>
 */
public final class CuratedStationsCatalog {

    /** Prefix used to derive deterministic UUIDs for bundled curated stations. */
    public static final String UUID_PREFIX = "radiodroid-curated:";

    public final int version;
    @NonNull public final List<DataRadioStation> stations;

    private CuratedStationsCatalog(int version, @NonNull List<DataRadioStation> stations) {
        this.version = version;
        this.stations = stations;
    }

    /** Deterministic UUID derived from the curated station's normalized stream URL. */
    @NonNull
    public static String uuidOf(@NonNull String streamUrl) {
        String key = streamUrl.trim().toLowerCase(Locale.US);
        return UUID.nameUUIDFromBytes((UUID_PREFIX + key).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** Parses the bundled curated stations JSON asset. */
    @NonNull
    public static CuratedStationsCatalog parse(@NonNull String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        int version = root.getInt("version");
        if (version < 1) {
            throw new JSONException("Invalid curated catalog version: " + version);
        }
        JSONArray array = root.getJSONArray("stations");
        List<DataRadioStation> result = new ArrayList<>(array.length());
        Set<String> seenUrls = new LinkedHashSet<>();

        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.getJSONObject(i);
            String name = obj.optString("name", "").trim();
            String streamUrl = obj.optString("streamUrl", "").trim();
            if (name.isEmpty() || streamUrl.isEmpty() || !streamUrl.startsWith("https://")) {
                throw new JSONException("Invalid curated station at index " + i);
            }
            String normKey = streamUrl.toLowerCase(Locale.US);
            if (!seenUrls.add(normKey)) {
                throw new JSONException("Duplicate curated stream URL: " + streamUrl);
            }

            DataRadioStation station = new DataRadioStation();
            station.StationUuid = uuidOf(streamUrl);
            station.StationId = "";
            station.ChangeUuid = "";
            station.Name = name;
            station.StreamUrl = streamUrl;
            station.HomePageUrl = obj.optString("homePageUrl", "").trim();
            station.IconUrl = obj.optString("iconUrl", "").trim();
            station.Country = obj.optString("country", "").trim();
            station.CountryCode = obj.optString("countryCode", "").trim();
            station.State = "";
            station.Language = obj.optString("language", "").trim();
            station.TagsAll = obj.optString("tags", "").trim();
            station.Codec = obj.optString("codec", "").trim();
            station.Bitrate = Math.max(0, obj.optInt("bitrate", 0));
            station.Hls = obj.optBoolean("hls", false);
            station.Working = true;
            station.ClickCount = 0;
            station.Votes = 0;
            station.latitude = 0;
            station.longitude = 0;
            station.hasGeoInfo = false;
            station.Group = obj.optString("group", "Curated").trim();
            station.XmPlaylistChannelId = "";
            station.XmPlaylistChannelNumber = "";
            station.XtreamStreamId = "";
            station.setImported(true);
            result.add(station);
        }
        return new CuratedStationsCatalog(version, result);
    }
}
