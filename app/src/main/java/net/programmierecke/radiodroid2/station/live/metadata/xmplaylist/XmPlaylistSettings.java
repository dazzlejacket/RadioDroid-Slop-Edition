package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

/**
 * The settings of the SiriusXM integration.
 *
 * <p>The keys live in one place, so that the import screen, where the
 * channels come from, and the player, that looks the track up, cannot drift
 * apart.</p>
 */
public final class XmPlaylistSettings {

    /**
     * The key of the setting that switches the SiriusXM lookup on.
     *
     * <p>The streams of the SiriusXM channels do not report the track that is
     * played, so the name of it is looked up at the xmplaylist service.</p>
     */
    public static final String PREF_ENABLED = "xmplaylist_enabled";

    /**
     * Whether the lookup is on when the user did not say otherwise.
     *
     * <p>The lookup is on by default, because the user asked for the stations
     * of a SiriusXM channel and not for a silence. It does not tell the
     * service which stations the user has: the name of the channel is only
     * compared with the list of the channels of the service, which is
     * fetched once and kept for hours. Only the channel that was found is
     * asked for, and only its deeplink leaves the device.</p>
     */
    public static final boolean DEFAULT_ENABLED = true;

    private XmPlaylistSettings() {
    }

    /**
     * The preferences the setting is kept in.
     */
    @NonNull
    private static SharedPreferences preferences(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    /**
     * Whether the lookup of the track is switched on.
     */
    public static boolean isEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_ENABLED, DEFAULT_ENABLED);
    }

    /**
     * Switches the lookup of the track on or off and remembers the choice.
     */
    public static void setEnabled(@NonNull Context context, boolean enabled) {
        preferences(context).edit().putBoolean(PREF_ENABLED, enabled).apply();
    }
}
