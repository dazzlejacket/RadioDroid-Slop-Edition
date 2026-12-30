package net.programmierecke.radiodroid2.archives;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Packs and unpacks a list of {@link ArchiveTrack} entries into JSON so
 * {@code PlayerService} can share the loaded tracklist with UI screens over AIDL.
 */
public final class ArchiveTrackJson {

    private ArchiveTrackJson() {
    }

    @NonNull
    public static String pack(@NonNull List<ArchiveTrack> tracks) {
        JSONArray array = new JSONArray();
        for (ArchiveTrack t : tracks) {
            JSONObject obj = new JSONObject();
            try {
                if (t.offsetSeconds != null) {
                    obj.put("offsetSeconds", t.offsetSeconds.longValue());
                }
                obj.put("artist", t.artist);
                obj.put("title", t.title);
                if (t.album != null) obj.put("album", t.album);
                if (t.label != null) obj.put("label", t.label);
                if (t.year != null) obj.put("year", t.year);
                if (t.artworkUrl != null) obj.put("artworkUrl", t.artworkUrl);
                if (t.audioUrl != null) obj.put("audioUrl", t.audioUrl);
                if (t.durationSeconds > 0L) obj.put("durationSeconds", t.durationSeconds);
                array.put(obj);
            } catch (Exception ignored) {
            }
        }
        return array.toString();
    }

    @NonNull
    public static List<ArchiveTrack> unpack(@Nullable String json) {
        List<ArchiveTrack> tracks = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return tracks;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                Long offset = obj.has("offsetSeconds") && !obj.isNull("offsetSeconds")
                        ? obj.optLong("offsetSeconds", -1L) : null;
                if (offset != null && offset < 0L) offset = null;
                tracks.add(new ArchiveTrack(
                        offset,
                        obj.optString("artist", ""),
                        obj.optString("title", ""),
                        optStringOrNull(obj, "album"),
                        optStringOrNull(obj, "label"),
                        optStringOrNull(obj, "year"),
                        optStringOrNull(obj, "artworkUrl"),
                        optStringOrNull(obj, "audioUrl"),
                        obj.optLong("durationSeconds", 0L)
                ));
            }
        } catch (Exception ignored) {
        }
        return tracks;
    }

    @Nullable
    private static String optStringOrNull(@NonNull JSONObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.isNull(key)) return null;
        String value = obj.optString(key, "");
        return value.isEmpty() ? null : value;
    }
}
