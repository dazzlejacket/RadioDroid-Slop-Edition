package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.net.InetAddress;
import java.util.Locale;

import net.programmierecke.radiodroid2.http.NetworkGuard;

import okhttp3.HttpUrl;

/** No credentials or private destinations may enter automatic discovery. */
public final class DiscoverySecurity {
    private DiscoverySecurity() { }

    public static boolean allowedUrl(HttpUrl url) {
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.encodedQuery() != null || url.fragment() != null) return false;
        String host = url.host().toLowerCase(Locale.ROOT);
        return host.contains(".") && !host.endsWith(".local") && !host.endsWith(".localhost")
                && !host.endsWith(".internal") && !host.endsWith(".lan");
    }

    /**
     * Whether the host of an address may be asked.
     *
     * <p>An address that the user typed with their own hands may carry a
     * question in its tail, and the user decides where it goes. The host
     * still has to be a host of the world and not one of the private
     * networks of the house.</p>
     */
    public static boolean allowedHost(HttpUrl url) {
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.fragment() != null) return false;
        String host = url.host().toLowerCase(Locale.ROOT);
        return host.contains(".") && !host.endsWith(".local") && !host.endsWith(".localhost")
                && !host.endsWith(".internal") && !host.endsWith(".lan");
    }

    public static boolean publicAddress(InetAddress address) {
        return NetworkGuard.publicAddress(address);
    }
}
