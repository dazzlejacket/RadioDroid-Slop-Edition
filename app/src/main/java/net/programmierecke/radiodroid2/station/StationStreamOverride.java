package net.programmierecke.radiodroid2.station;

import android.content.Context;
import net.programmierecke.radiodroid2.utils.AppPreferences;
import okhttp3.HttpUrl;

/** A user-selected stream address keyed by the existing station identity. */
public final class StationStreamOverride {
    private static final String PREFIX = "station_stream_override_";

    private StationStreamOverride() {}

    public static String get(Context context, String stationId) {
        return AppPreferences.of(context).getString(PREFIX + stationId, null);
    }

    static boolean save(Context context, String stationId, String address) {
        if (stationId == null || stationId.isEmpty()) return false;
        HttpUrl url = HttpUrl.parse(address);
        if (!address.isEmpty() && url == null) return false;
        if (url == null) {
            AppPreferences.of(context).edit().remove(PREFIX + stationId).apply();
        } else {
            AppPreferences.of(context).edit().putString(PREFIX + stationId, address).apply();
        }
        return true;
    }
}
