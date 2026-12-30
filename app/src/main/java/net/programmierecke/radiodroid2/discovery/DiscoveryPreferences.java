package net.programmierecke.radiodroid2.discovery;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.utils.AppPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * Persists locally dismissed stations ("Not interested") for the For You tab.
 */
public final class DiscoveryPreferences {

    private static final String KEY_DISMISSED_UUIDS = "discovery_dismissed_station_uuids";
    private static final String KEY_MUTED_TAGS = "discovery_muted_tags";

    private DiscoveryPreferences() {
    }

    @NonNull
    public static Set<String> getDismissedStationIds(@NonNull Context context) {
        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        Set<String> stored = prefs.getStringSet(KEY_DISMISSED_UUIDS, null);
        return stored == null ? new HashSet<String>() : new HashSet<String>(stored);
    }

    public static void dismissStation(@NonNull Context context, @NonNull String stationUuid) {
        if (stationUuid.trim().isEmpty()) {
            return;
        }
        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        Set<String> updated = getDismissedStationIds(context);
        updated.add(stationUuid.trim());
        prefs.edit().putStringSet(KEY_DISMISSED_UUIDS, updated).apply();
    }

    public static void restoreStation(@NonNull Context context, @NonNull String stationUuid) {
        if (stationUuid.trim().isEmpty()) {
            return;
        }
        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        Set<String> updated = getDismissedStationIds(context);
        updated.remove(stationUuid.trim());
        prefs.edit().putStringSet(KEY_DISMISSED_UUIDS, updated).apply();
    }

    public static void clearDismissed(@NonNull Context context) {
        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        prefs.edit().remove(KEY_DISMISSED_UUIDS).apply();
    }

    @NonNull
    public static Set<String> getMutedTags(@NonNull Context context) {
        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        Set<String> stored = prefs.getStringSet(KEY_MUTED_TAGS, null);
        return stored == null ? new HashSet<String>() : new HashSet<String>(stored);
    }
}
