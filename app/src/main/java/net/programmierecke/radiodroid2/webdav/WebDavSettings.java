/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import androidx.annotation.NonNull;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Immutable WebDAV connection settings.
 *
 * <p>The constructor validates the input, because the values come straight
 * from the preferences and are then used to build request URLs. A malformed
 * value must never reach the HTTP layer.</p>
 */
public final class WebDavSettings {

    private final String url;
    private final String directory;
    private final String username;
    private final String password;

    public WebDavSettings(@NonNull String url, @NonNull String username, @NonNull String password) {
        this(url, "", username, password);
    }

    public WebDavSettings(@NonNull String url, @NonNull String directory,
                          @NonNull String username, @NonNull String password) {
        this.url = normalizeUrl(url);
        this.directory = normalizeDirectory(directory);
        this.username = require(username, "username");
        this.password = require(password, "password");
    }

    @NonNull
    public String getUrl() {
        return url;
    }

    @NonNull
    public String getDirectory() {
        return directory;
    }

    @NonNull
    public String getUsername() {
        return username;
    }

    @NonNull
    public String getPassword() {
        return password;
    }

    /**
     * The base URL of the backup folder: the server URL plus the optional
     * sub directory. Always ends with a slash.
     */
    @NonNull
    public String getBaseUrl() {
        return directory.isEmpty() ? url : url + directory + "/";
    }

    /**
     * Normalises a user supplied sub directory.
     *
     * <p>Strips leading and trailing slashes, collapses repeated slashes and
     * rejects anything that could escape the configured folder.</p>
     */
    @NonNull
    public static String normalizeDirectory(@NonNull String value) {
        String input = value.trim();
        if (input.isEmpty()) {
            return "";
        }
        for (int i = 0; i < input.length(); i++) {
            if (Character.isISOControl(input.charAt(i))) {
                throw new IllegalArgumentException("Invalid directory");
            }
        }
        if (input.contains("\\")) {
            throw new IllegalArgumentException("Invalid directory");
        }

        String normalized = input.replaceAll("/+", "/");
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty()) {
            return "";
        }

        String lower = normalized.toLowerCase(Locale.US);
        if (lower.contains("%2e%2e") || lower.contains("%2f")) {
            throw new IllegalArgumentException("Invalid directory path");
        }
        for (String segment : normalized.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("Invalid directory path");
            }
        }
        return normalized;
    }

    /**
     * Normalises a user supplied server URL.
     *
     * <p>Only http and https are accepted, credentials in the URL are refused
     * (they would end up in the log) and path traversal is rejected.</p>
     */
    @NonNull
    public static String normalizeUrl(@NonNull String value) {
        String input = require(value, "url").trim();
        for (int i = 0; i < input.length(); i++) {
            if (Character.isISOControl(input.charAt(i))) {
                throw new IllegalArgumentException("Invalid URL");
            }
        }

        URI uri;
        try {
            uri = new URI(input);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL");
        }

        String scheme = uri.getScheme();
        if (scheme == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("Invalid URL scheme");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Invalid URL");
        }

        String path = uri.getPath();
        if (path != null) {
            String lower = path.toLowerCase(Locale.US);
            if (lower.contains("/../") || lower.endsWith("/..")
                    || lower.contains("/./") || lower.endsWith("/.")
                    || lower.contains("%2e%2e") || lower.contains("%2f")) {
                throw new IllegalArgumentException("Invalid URL path");
            }
        }

        return input.endsWith("/") ? input : input + "/";
    }

    @NonNull
    private static String require(@NonNull String value, @NonNull String name) {
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing " + name);
        }
        return value;
    }
}
