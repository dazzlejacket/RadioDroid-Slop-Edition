package net.programmierecke.radiodroid2.http;

import androidx.annotation.NonNull;

import java.net.InetAddress;

/**
 * The rule that says which addresses of the network may be asked.
 *
 * <p>The app asks a place of the internet for the name of a song, and the
 * name of the place comes from a document that the app did not write. A
 * document could name an address of the house of the user, so every address
 * is looked at before it is asked, and an address of a private network is
 * refused.</p>
 */
public final class NetworkGuard {

    private NetworkGuard() {
    }

    /**
     * Whether the address may be asked.
     *
     * @param address the address of the place
     * @return true when the place is a place of the internet.
     */
    public static boolean publicAddress(@NonNull InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 16) {
            // Only global unicast IPv6; this also excludes IPv4-mapped and
            // translation ranges.
            return (bytes[0] & 0xe0) == 0x20 && !((bytes[0] & 255) == 0x20
                    && (bytes[1] & 255) == 1 && (bytes[2] & 255) == 0x0d
                    && (bytes[3] & 255) == 0xb8);
        }
        int a = bytes[0] & 255, b = bytes[1] & 255;
        return a != 0 && a != 10 && a != 127 && a < 224
                && !(a == 100 && b >= 64 && b <= 127)
                && !(a == 169 && b == 254) && !(a == 172 && b >= 16 && b <= 31)
                && !(a == 192 && (b == 168 || b == 0 || b == 2))
                && !(a == 198 && (b == 18 || b == 19 || b == 51))
                && !(a == 203 && b == 0);
    }
}
