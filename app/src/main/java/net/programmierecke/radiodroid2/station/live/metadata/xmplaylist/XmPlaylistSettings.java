package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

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
     * played, so the name of it is looked up at the xmplaylist service. The
     * lookup sends the name of the channel to another service, so it is
     * switched off unless the user wants it.</p>
     */
    public static final String PREF_ENABLED = "xmplaylist_enabled";

    private XmPlaylistSettings() {
    }
}
