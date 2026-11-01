package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the addresses of streams in the text of a page of a station.
 *
 * <p>The text of a page holds the address of the stream in many places: in a
 * player of the page, in a script that sets the player up, or in a panel of
 * the server of the station. The class looks at all of them and names the
 * ones that may be a radio stream.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class PageStreamExtractor {

    /** The addresses that are written in the text of a page. */
    private static final Pattern[] STREAM_PATTERNS = {
            // The attribute of an element of audio or of a source.
            Pattern.compile("<(?:audio|source)[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE),
            // The name of a stream in a script, for example "streamUrl".
            Pattern.compile("[\"']?(?:streamUrl|stream_url|audioUrl|audio_url|audioSrc|audio_src|"
                    + "srcStream|src_stream|listenUrl|listen_url|radioUrl|radio_url|mp3|playlist|"
                    + "hls_url|hlsUrl|src)[\"']?\\s*[:=]\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE),
            // The address in a script of a player that writes it without a name.
            Pattern.compile("[\"']((?:https?:)?//[^\"']*?(?::8000|:8001|:8080|listen|stream|audio|radio|"
                    + "live|mp3|aac|ogg|opus|m3u8|pls)[^\"']*)[\"']", Pattern.CASE_INSENSITIVE),
            // The address of a page of a panel.
            Pattern.compile("[\"']?(?:baseUrl|base_url|streamEndpoint|apiUrl|api_url)[\"']?\\s*[:=]\\s*"
                    + "[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    };

    /** The addresses of the players of other sites. */
    private static final Pattern EMBED_PATTERN = Pattern.compile(
            "<iframe[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    /** The addresses of the scripts of a page. */
    private static final Pattern SCRIPT_PATTERN = Pattern.compile(
            "<script[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    /** The parts of an address that never belong to the address of a stream. */
    private static final String[] NOT_A_STREAM = {
            ".css", ".js", ".json", ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp", ".ico",
            ".woff", ".woff2", ".ttf", ".eot", ".html", ".htm", ".php", ".xml", ".pdf", ".zip",
            ".mp4", ".webm", ".avi", ".mov", ".m3u8"
    };

    /** The hosts whose pages are never a stream of a station. */
    private static final String[] BLOCKED_EMBED_HOSTS = {
            "youtube.com", "www.youtube.com", "youtu.be", "youtube-nocookie.com",
            "vimeo.com", "player.vimeo.com", "dailymotion.com", "facebook.com",
            "instagram.com", "twitter.com", "tiktok.com", "ads.", "doubleclick.net",
            "googlesyndication.com", "google-analytics.com", "adservice.google"
    };

    private PageStreamExtractor() {
    }

    /**
     * Finds the addresses of streams in the text of a page.
     *
     * @param html     the text of the page, may be null.
     * @param baseUrl  the address the page was read from, used to make the
     *                 relative addresses whole. May be null.
     * @param limit    how many addresses are returned at most.
     * @return the addresses, the ones that are found first come first.
     */
    @NonNull
    public static List<String> streamsOf(@Nullable String html, @Nullable String baseUrl, int limit) {
        Set<String> found = new LinkedHashSet<>();
        if (html == null || html.isEmpty()) {
            return new ArrayList<>();
        }
        for (Pattern pattern : STREAM_PATTERNS) {
            Matcher matcher = pattern.matcher(html);
            while (matcher.find() && found.size() < limit) {
                String address = resolve(matcher.group(1), baseUrl);
                if (isStreamAddress(address)) {
                    found.add(address);
                }
            }
            if (found.size() >= limit) {
                break;
            }
        }
        return new ArrayList<>(found);
    }

    /**
     * Finds the addresses of the players of other sites in a page.
     *
     * @param html    the text of the page, may be null.
     * @param baseUrl the address the page was read from, may be null.
     * @param limit   how many addresses are returned at most.
     * @return the addresses.
     */
    @NonNull
    public static List<String> embedsOf(@Nullable String html, @Nullable String baseUrl, int limit) {
        Set<String> found = new LinkedHashSet<>();
        if (html == null || html.isEmpty()) {
            return new ArrayList<>();
        }
        Matcher matcher = EMBED_PATTERN.matcher(html);
        while (matcher.find() && found.size() < limit) {
            String address = resolve(matcher.group(1), baseUrl);
            if (address.isEmpty() || isBlockedEmbed(address)) {
                continue;
            }
            found.add(address);
        }
        return new ArrayList<>(found);
    }

    /**
     * Finds the addresses of the scripts of a page.
     *
     * @param html    the text of the page, may be null.
     * @param baseUrl the address the page was read from, may be null.
     * @param limit   how many addresses are returned at most.
     * @return the addresses.
     */
    @NonNull
    public static List<String> scriptsOf(@Nullable String html, @Nullable String baseUrl, int limit) {
        Set<String> found = new LinkedHashSet<>();
        if (html == null || html.isEmpty()) {
            return new ArrayList<>();
        }
        Matcher matcher = SCRIPT_PATTERN.matcher(html);
        while (matcher.find() && found.size() < limit) {
            String address = resolve(matcher.group(1), baseUrl);
            if (address.isEmpty() || !address.toLowerCase(Locale.US).contains(".js")) {
                continue;
            }
            found.add(address);
        }
        return new ArrayList<>(found);
    }

    /**
     * Whether the address may be the address of a radio stream.
     *
     * <p>The address of a page, of a script or of a picture is never a
     * stream. The address of a list of the parts of a stream is a stream that
     * the player must read first, and the app reads such a list itself.</p>
     *
     * @param address the address to look at.
     * @return true when the address may be a radio stream.
     */
    public static boolean isStreamAddress(@Nullable String address) {
        if (address == null) {
            return false;
        }
        String lower = address.trim().toLowerCase(Locale.US);
        if (lower.isEmpty()) {
            return false;
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        if (lower.startsWith("data:") || lower.startsWith("blob:")) {
            return false;
        }
        String withoutQuery = lower;
        int question = withoutQuery.indexOf('?');
        if (question > 0) {
            withoutQuery = withoutQuery.substring(0, question);
        }
        for (String suffix : NOT_A_STREAM) {
            if (withoutQuery.endsWith(suffix)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the address is of a host whose pages are never a stream.
     *
     * @param address the address to look at.
     * @return true when the host is on the list of the hosts that are not
     *         read.
     */
    public static boolean isBlockedEmbed(@Nullable String address) {
        if (address == null) {
            return true;
        }
        String host = StationUrlNormalizer.hostOf(address);
        if (host.isEmpty()) {
            return true;
        }
        for (String blocked : BLOCKED_EMBED_HOSTS) {
            if (host.equals(blocked) || host.endsWith("." + blocked)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Makes a relative address whole.
     *
     * @param address the address as it was written.
     * @param baseUrl the address of the page, may be null.
     * @return the whole address, or the address itself when it cannot be
     *         made whole.
     */
    @NonNull
    public static String resolve(@Nullable String address, @Nullable String baseUrl) {
        if (address == null) {
            return "";
        }
        String text = address.trim();
        if (text.isEmpty()) {
            return "";
        }
        if (text.startsWith("http://") || text.startsWith("https://")) {
            return text;
        }
        if (text.startsWith("//")) {
            return "https:" + text;
        }
        if (baseUrl == null || baseUrl.isEmpty()) {
            return "";
        }
        try {
            java.net.URL base = new java.net.URL(baseUrl);
            java.net.URL resolved = new java.net.URL(base, text);
            return resolved.toString();
        } catch (java.net.MalformedURLException e) {
            return "";
        }
    }
}
