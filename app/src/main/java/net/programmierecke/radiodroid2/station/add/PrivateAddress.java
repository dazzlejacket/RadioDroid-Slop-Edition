package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * The rule that says which hosts of a private network the search may ask.
 *
 * <p>The user gives one address, and the app walks away from it: it reads the
 * page of the station, the scripts of the page, the panels of the server and
 * the players that another site holds. Every one of those places may name an
 * address of the network of the user, and the app must not ask it on its own.
 * A page that names a printer of the house would otherwise make the app knock
 * on the door of that printer.</p>
 *
 * <p>The rule is narrow on purpose. The address the user typed is always
 * asked, because a station in the network of the user is a real thing that the
 * user wants. Only the addresses that the app found by itself are held to the
 * rule, and such an address is allowed when it is a place of the internet or
 * when it is the same door the user opened. A station of the house is
 * therefore found, and a page cannot send the app to a door of the house that
 * the user did not open.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that the rule
 * can be checked in a unit test.</p>
 */
public final class PrivateAddress {

    /** The names that always name the machine itself or the network of the
     *  user, whatever they are called. */
    private static final String[] LOCAL_NAMES = {
            "localhost", "localhost.localdomain", "ip6-localhost", "ip6-loopback",
            "broadcasthost", "local", "localdomain", "internal", "home.arpa"
    };

    private PrivateAddress() {
    }

    /**
     * Whether the address may be asked, when it was found by the app itself.
     *
     * @param url             the address that the app found.
     * @param allowedAddress  the door that the user opened, which may be empty.
     * @return true when the address may be asked.
     */
    public static boolean isAllowed(@Nullable String url, @Nullable String allowedAddress) {
        String host = hostOf(url);
        if (host.isEmpty() || !looksLikeHost(host)) {
            // A text that is not an address is not asked.
            return false;
        }
        if (isPrivate(host)) {
            // The door of the user is the one that stays open.
            return authorityOf(url).equals(authorityOf(allowedAddress));
        }
        return true;
    }

    /**
     * Whether the name can be the name of a host.
     *
     * <p>A name of a host holds no spaces and no other white space. A text
     * with spaces in it is not an address and is not asked.</p>
     *
     * @param host the name of the host.
     * @return true when the name can be the name of a host.
     */
    private static boolean looksLikeHost(@NonNull String host) {
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the host is a host of a private network.
     *
     * @param host the name of the host.
     * @return true when the host is not a place of the internet.
     */
    public static boolean isPrivate(@Nullable String host) {
        String name = normalizeHost(host);
        if (name.isEmpty()) {
            return false;
        }
        if (isLocalName(name)) {
            return true;
        }
        if (isIpv4(name)) {
            return isPrivateIpv4(name);
        }
        if (isIpv6(name)) {
            return isPrivateIpv6(name);
        }
        // A name of the network of the user ends in one of the endings that
        // are used for it.
        return name.endsWith(".local") || name.endsWith(".localhost")
                || name.endsWith(".internal") || name.endsWith(".home.arpa");
    }

    /**
     * Whether the name of the host is one of the names that always name the
     * machine itself.
     */
    private static boolean isLocalName(@NonNull String name) {
        for (String local : LOCAL_NAMES) {
            if (name.equals(local)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the name is the written form of an address of the internet,
     * version four.
     */
    private static boolean isIpv4(@NonNull String name) {
        String[] parts = name.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            for (int i = 0; i < part.length(); i++) {
                if (part.charAt(i) < '0' || part.charAt(i) > '9') {
                    return false;
                }
            }
            if (Integer.parseInt(part) > 255) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the address of the internet, version four, is in a network that
     * is not reachable from the outside.
     */
    private static boolean isPrivateIpv4(@NonNull String name) {
        String[] parts = name.split("\\.", -1);
        int a = Integer.parseInt(parts[0]);
        int b = Integer.parseInt(parts[1]);
        if (a == 0 || a == 127 || a >= 224) {
            // The address of this machine, the loopback, the reserved and
            // the places of the multicast.
            return true;
        }
        if (a == 10) {
            return true;
        }
        if (a == 172 && b >= 16 && b <= 31) {
            return true;
        }
        if (a == 192 && b == 168) {
            return true;
        }
        if (a == 169 && b == 254) {
            // The address that names the address of the machine itself, and
            // the address of the service of the cloud.
            return true;
        }
        if (a == 100 && b >= 64 && b <= 127) {
            // The addresses that the internet gives to the inside of a
            // network.
            return true;
        }
        if (a == 192 && b == 0) {
            return true;
        }
        return false;
    }

    /**
     * Whether the name is the written form of an address of the internet,
     * version six.
     */
    private static boolean isIpv6(@NonNull String name) {
        String text = name;
        if (text.startsWith("[") && text.endsWith("]")) {
            text = text.substring(1, text.length() - 1);
        }
        if (!text.contains(":")) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean allowed = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == ':' || c == '.';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the address of the internet, version six, is in a network that
     * is not reachable from the outside.
     */
    private static boolean isPrivateIpv6(@NonNull String name) {
        String text = name;
        if (text.startsWith("[") && text.endsWith("]")) {
            text = text.substring(1, text.length() - 1);
        }
        if (text.equals("::") || text.equals("::1")) {
            return true;
        }
        if (text.startsWith("fe80") || text.startsWith("fe9") || text.startsWith("fea")
                || text.startsWith("feb")) {
            // The addresses that name the machine itself.
            return true;
        }
        if (text.startsWith("fc") || text.startsWith("fd")) {
            // The addresses that the internet gives to the inside of a
            // network.
            return true;
        }
        if (text.startsWith("ff")) {
            // The places of the multicast.
            return true;
        }
        return false;
    }

    /**
     * Whether the address carries the name of an account.
     *
     * <p>An address of the form {@code http://name:secret@host/stream} holds
     * the name and the secret of an account. Such an address must not be
     * given to a service of other people.</p>
     *
     * @param url the address.
     * @return true when the address carries a name of an account.
     */
    public static boolean hasAccount(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String text = url.trim();
        int scheme = text.indexOf("://");
        if (scheme >= 0) {
            text = text.substring(scheme + 3);
        }
        int slash = text.indexOf('/');
        String authority = slash >= 0 ? text.substring(0, slash) : text;
        return authority.contains("@");
    }

    /**
     * Whether the address carries a question.
     *
     * <p>A question holds the things that a service needs to know about the
     * user, and a token is often one of them. Such an address must not be
     * given to a service of other people.</p>
     *
     * @param url the address.
     * @return true when the address carries a question.
     */
    public static boolean hasQuery(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String text = url.trim();
        int scheme = text.indexOf("://");
        if (scheme >= 0) {
            text = text.substring(scheme + 3);
        }
        return text.indexOf('?') >= 0;
    }

    /**
     * The name of the host of an address, without the name of the scheme,
     * without the port and without the name of the account.
     *
     * @param url the address.
     * @return the name of the host, or an empty string when there is none.
     */
    @NonNull
    public static String hostOf(@Nullable String url) {
        String text = withoutScheme(url);
        // An address of the internet, version six, is written in brackets,
        // and the brackets hold the colon of the address.
        if (text.startsWith("[")) {
            int end = text.indexOf(']');
            return end > 0 ? text.substring(0, end + 1) : text;
        }
        int colon = text.indexOf(':');
        if (colon >= 0) {
            text = text.substring(0, colon);
        }
        return text;
    }

    /**
     * The door of an address: the name of the host and the port, when the
     * address names one.
     *
     * <p>The port is a part of the door, because a service of the house and
     * a service of the internet can be on the same machine, and only the one
     * that the user opened may be asked.</p>
     *
     * @param url the address.
     * @return the door of the address, or an empty string when there is none.
     */
    @NonNull
    public static String authorityOf(@Nullable String url) {
        return withoutScheme(url);
    }

    /**
     * The address without the name of the scheme, without the path, without
     * the question and without the name of the account.
     */
    @NonNull
    private static String withoutScheme(@Nullable String url) {
        if (url == null) {
            return "";
        }
        String text = url.trim().toLowerCase(Locale.US);
        int scheme = text.indexOf("://");
        if (scheme >= 0) {
            text = text.substring(scheme + 3);
        }
        int slash = text.indexOf('/');
        if (slash >= 0) {
            text = text.substring(0, slash);
        }
        int question = text.indexOf('?');
        if (question >= 0) {
            text = text.substring(0, question);
        }
        int at = text.lastIndexOf('@');
        if (at >= 0) {
            text = text.substring(at + 1);
        }
        return text;
    }

    /**
     * The name of a host, in the shape that the rules compare.
     *
     * @param host the name of the host, may be null.
     * @return the name of the host, in small letters.
     */
    @NonNull
    private static String normalizeHost(@Nullable String host) {
        if (host == null) {
            return "";
        }
        return host.trim().toLowerCase(Locale.US);
    }
}
