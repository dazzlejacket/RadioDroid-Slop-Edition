package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds the stream of a station when the user gives the address of the page
 * of the station.
 *
 * <p>The search runs in steps. Each step is a place where the address of a
 * stream may be found, and the steps are tried in the order of how likely
 * they are to hold the right answer:</p>
 *
 * <ol>
 * <li>The address that the user typed may already serve the sound of the
 * station. Then the search is over at once.</li>
 * <li>The directory of the radio browser may know the station. It is asked
 * by the word of the name of the host of the address.</li>
 * <li>The page of the station may name the stream.</li>
 * <li>The scripts of the page and the panels of the server of the station
 * may name the stream.</li>
 * <li>The players that another site holds may name the stream.</li>
 * </ol>
 *
 * <p>Every address that a step finds is asked about before it is offered.
 * An address that does not serve a radio stream is never offered to the
 * user, so that a picture of an advertisement or a video cannot be taken for
 * a station.</p>
 *
 * <p>More than one stream is a question to the user and not a guess. The
 * branches of one network publish the same address of the page of their
 * brand, and a guess could easily be a station of another country.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * step of the search can be checked in a unit test.</p>
 */
public class StationUrlResolver {

    private static final String TAG = "StationUrlResolver";

    /** How many stations of the directory are looked for at most. */
    public static final int DIRECTORY_LIMIT = 50;

    /** How many addresses of a page are looked at at most. */
    public static final int PAGE_LIMIT = 25;

    /** How many scripts of a page are read at most. */
    public static final int SCRIPT_LIMIT = 5;

    /** How many players of other sites are looked at at most. */
    public static final int EMBED_LIMIT = 5;

    /** The address of the panel of an azuracast and of an icecast. */
    private static final String[] PANEL_PATHS = {
            "/api/nowplaying",
            "/status-json.xsl",
            "/statistics?json=1"
    };

    /**
     * Reports the step that the search is at.
     */
    public interface StageListener {
        /**
         * Reports the step that the search is at.
         *
         * @param stage the step.
         */
        void onStage(@NonNull ResolverStage stage);
    }

    private final ResolverEnvironment environment;

    /**
     * The search.
     *
     * @param environment the things that the search needs from the outside.
     */
    public StationUrlResolver(@NonNull ResolverEnvironment environment) {
        this.environment = environment;
    }

    /**
     * Finds the stream of a station.
     *
     * @param input    the address as the user wrote it.
     * @param listener the place that the steps are reported to, may be null.
     * @return what the search found.
     */
    @NonNull
    public Resolution resolve(@Nullable String input, @Nullable StageListener listener) {
        String url = StationUrlNormalizer.normalize(input);
        if (url.isEmpty()) {
            return Resolution.notFound("not-an-address", false);
        }

        // Step 1: the address may already serve the sound of the station.
        report(listener, ResolverStage.CHECKING_URL);
        StreamProber.ProbeResult typed = environment.probe(url);
        if (typed.playable) {
            AppLog.d(TAG, "the address of the user already serves a stream");
            return Resolution.found(new StreamCandidate(typed.finalUrl.isEmpty() ? url : typed.finalUrl,
                    StreamCandidate.Origin.TYPED, "", url, typed.contentType));
        }
        if (typed.tlsBlocked) {
            return Resolution.notFound("tls-blocked", true);
        }

        // Step 2: the directory of the radio browser may know the station.
        report(listener, ResolverStage.FINDING_STATION);
        Resolution fromDirectory = fromDirectory(url);
        if (fromDirectory.outcome != Resolution.Outcome.NOT_FOUND) {
            return fromDirectory;
        }

        // Step 3, 4 and 5: the page of the station, the scripts of the page,
        // the panels of the server and the players of other sites. The page
        // is read once and used by all three steps.
        report(listener, ResolverStage.TESTING_STREAMS);
        ResolverEnvironment.Document page = environment.read(url);

        Resolution fromPage = fromPage(page, url);
        if (fromPage.outcome != Resolution.Outcome.NOT_FOUND) {
            return fromPage;
        }

        Resolution fromScripts = fromScripts(page);
        if (fromScripts.outcome != Resolution.Outcome.NOT_FOUND) {
            return fromScripts;
        }

        Resolution fromPanels = fromPanels(url);
        if (fromPanels.outcome != Resolution.Outcome.NOT_FOUND) {
            return fromPanels;
        }

        Resolution fromEmbeds = fromEmbeds(page);
        if (fromEmbeds.outcome != Resolution.Outcome.NOT_FOUND) {
            return fromEmbeds;
        }

        return Resolution.notFound("nothing-found", false);
    }
    /**
     * Asks the directory of the radio browser for the station.
     *
     * <p>The directory has no search by the address of a page of a station,
     * so it is asked by the word of the name of the host. Only the stations
     * whose page of the station has the same host are kept, because a station
     * that only shares a word with the name is another station.</p>
     *
     * @param url the address of the user.
     * @return what the directory holds.
     */
    @NonNull
    private Resolution fromDirectory(@NonNull String url) {
        String host = StationUrlNormalizer.hostOf(url);
        String keywords = StationUrlNormalizer.nameKeywordsOf(url);
        if (keywords.isEmpty()) {
            return Resolution.notFound("no-keywords", false);
        }
        List<ResolverEnvironment.DirectoryStation> stations =
                environment.searchDirectory(keywords, DIRECTORY_LIMIT);
        List<StreamCandidate> matches = new ArrayList<>();
        String allowedAddress = PrivateAddress.authorityOf(url);
        for (ResolverEnvironment.DirectoryStation station : stations) {
            String stationHost = StationUrlNormalizer.hostOf(station.homePageUrl);
            if (stationHost.isEmpty() || !stationHost.equals(host)) {
                continue;
            }
            if (station.streamUrl.isEmpty()) {
                continue;
            }
            if (!PrivateAddress.isAllowed(station.streamUrl, allowedAddress)) {
                // The directory is a service of other people, and its entry
                // may name a host of the network of the user.
                AppLog.d(TAG, "the directory named an address that is not asked");
                continue;
            }
            // Every address that the app offers is asked before it is
            // offered, so that a station of the directory that does not
            // play is not put in front of the user.
            StreamProber.ProbeResult result = environment.probe(station.streamUrl);
            if (!result.playable) {
                continue;
            }
            String finalUrl = result.finalUrl.isEmpty() ? station.streamUrl : result.finalUrl;
            matches.add(new StreamCandidate(finalUrl, StreamCandidate.Origin.DIRECTORY,
                    station.name, station.homePageUrl, result.contentType));
        }
        return toResult(matches);
    }

    /**
     * Looks for the stream in the text of the page of the station.
     *
     * @param page the page of the station, may be null.
     * @param url  the address of the page.
     * @return what the page holds.
     */
    @NonNull
    private Resolution fromPage(@Nullable ResolverEnvironment.Document page, @NonNull String url) {
        if (page == null) {
            return Resolution.notFound("no-page", false);
        }
        List<String> addresses = PageStreamExtractor.streamsOf(page.body, page.url, PAGE_LIMIT);
        return validate(addresses, StreamCandidate.Origin.PAGE, url);
    }

    /**
     * Looks for the stream in the scripts of the page of the station.
     *
     * @param page the page of the station, may be null.
     * @return what the scripts hold.
     */
    @NonNull
    private Resolution fromScripts(@Nullable ResolverEnvironment.Document page) {
        if (page == null) {
            return Resolution.notFound("no-page", false);
        }
        String allowedHost = PrivateAddress.authorityOf(page.url);
        List<String> scriptAddresses = PageStreamExtractor.scriptsOf(page.body, page.url, SCRIPT_LIMIT);
        List<String> addresses = new ArrayList<>();
        for (String scriptAddress : scriptAddresses) {
            if (!PrivateAddress.isAllowed(scriptAddress, allowedHost)) {
                AppLog.d(TAG, "a script of the page named an address that is not read");
                continue;
            }
            ResolverEnvironment.Document script = environment.read(scriptAddress);
            if (script == null) {
                continue;
            }
            addresses.addAll(PageStreamExtractor.streamsOf(script.body, script.url, PAGE_LIMIT));
        }
        return validate(addresses, StreamCandidate.Origin.SCRIPT, page.url);
    }

    /**
     * Asks the panels of the server of the station.
     *
     * <p>The panel of an azuracast names the mounts of the streams, and the
     * panel of an icecast names them too. The panel does not serve the sound
     * of the station, so the panel is read and the addresses that it names
     * are the ones that are asked about.</p>
     *
     * @param url the address of the station.
     * @return what the panels hold.
     */
    @NonNull
    private Resolution fromPanels(@NonNull String url) {
        List<String> addresses = new ArrayList<>();
        String allowedHost = PrivateAddress.authorityOf(url);
        for (String panelAddress : panelAddressesOf(url)) {
            if (!PrivateAddress.isAllowed(panelAddress, allowedHost)) {
                continue;
            }
            ResolverEnvironment.Document panel = environment.read(panelAddress);
            if (panel == null) {
                continue;
            }
            addresses.addAll(PanelMountExtractor.mountsOf(panel.body, panelAddress));
        }
        return validate(addresses, StreamCandidate.Origin.PANEL, url);
    }

    /**
     * Looks at the players that other sites hold.
     *
     * <p>A player of another site is a page, not a stream. It is read and
     * looked for the stream that it names.</p>
     *
     * @param page the page of the station, may be null.
     * @return what the players hold.
     */
    @NonNull
    private Resolution fromEmbeds(@Nullable ResolverEnvironment.Document page) {
        if (page == null) {
            return Resolution.notFound("no-page", false);
        }
        String allowedHost = PrivateAddress.authorityOf(page.url);
        List<String> addresses = PageStreamExtractor.embedsOf(page.body, page.url, EMBED_LIMIT);
        List<String> streams = new ArrayList<>();
        for (String address : addresses) {
            if (!PrivateAddress.isAllowed(address, allowedHost)) {
                AppLog.d(TAG, "a player of the page named an address that is not read");
                continue;
            }
            ResolverEnvironment.Document embed = environment.read(address);
            if (embed == null) {
                continue;
            }
            streams.addAll(PageStreamExtractor.streamsOf(embed.body, embed.url, PAGE_LIMIT));
        }
        return validate(streams, StreamCandidate.Origin.EMBED, page.url);
    }

    /**
     * The addresses of the panels of the server of a station.
     *
     * <p>The panels are asked on the address of the station and on the
     * address that serves the sound, because the panel often listens on
     * another port.</p>
     *
     * @param url the address of the station.
     * @return the addresses of the panels.
     */
    @NonNull
    static List<String> panelAddressesOf(@NonNull String url) {
        List<String> addresses = new ArrayList<>();
        String origin = originOf(url);
        if (origin.isEmpty()) {
            return addresses;
        }
        for (String path : PANEL_PATHS) {
            addresses.add(origin + path);
        }
        int port = portOf(url);
        if (port > 0 && port != 443 && port != 80) {
            String host = StationUrlNormalizer.hostOf(url);
            String scheme = url.toLowerCase(Locale.US).startsWith("https://") ? "https://" : "http://";
            addresses.add(scheme + host + "/api/nowplaying");
        }
        return addresses;
    }

    /**
     * The beginning of the address of a site, without a file.
     *
     * @param url the address to look at.
     * @return the beginning of the address, or an empty string.
     */
    @NonNull
    static String originOf(@NonNull String url) {
        try {
            java.net.URI uri = java.net.URI.create(url);
            String scheme = uri.getScheme();
            if (scheme == null || uri.getHost() == null) {
                return "";
            }
            int port = uri.getPort();
            StringBuilder origin = new StringBuilder();
            origin.append(scheme).append("://").append(uri.getHost());
            if (port > 0) {
                origin.append(':').append(port);
            }
            return origin.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * The port of an address.
     *
     * @param url the address to look at.
     * @return the port, or 0 when the address has none.
     */
    static int portOf(@NonNull String url) {
        try {
            return java.net.URI.create(url).getPort();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Asks the server about every address and keeps the ones that serve a
     * radio stream.
     *
     * @param addresses the addresses to ask about.
     * @param origin    the way the addresses were found.
     * @param homeUrl   the address of the page of the station.
     * @return what the addresses hold.
     */
    @NonNull
    private Resolution validate(@NonNull List<String> addresses, @NonNull StreamCandidate.Origin origin,
                                @NonNull String homeUrl) {
        String allowedHost = PrivateAddress.authorityOf(homeUrl);
        Set<String> seen = new LinkedHashSet<>();
        List<StreamCandidate> playable = new ArrayList<>();
        for (String address : addresses) {
            if (!seen.add(address)) {
                continue;
            }
            if (!PrivateAddress.isAllowed(address, allowedHost)) {
                // The page named a host of the network of the user. The user
                // did not ask for that host, so it is not asked.
                AppLog.d(TAG, "a candidate named an address that is not asked");
                continue;
            }
            StreamProber.ProbeResult result = environment.probe(address);
            if (!result.playable) {
                continue;
            }
            String finalUrl = result.finalUrl.isEmpty() ? address : result.finalUrl;
            playable.add(new StreamCandidate(finalUrl, origin, "", homeUrl, result.contentType));
        }
        return toResult(playable);
    }

    /**
     * Turns the streams that were found into the answer of the search.
     *
     * @param candidates the streams that were found.
     * @return the answer of the search.
     */
    @NonNull
    private static Resolution toResult(@NonNull List<StreamCandidate> candidates) {
        if (candidates.isEmpty()) {
            return Resolution.notFound("no-stream", false);
        }
        if (candidates.size() == 1) {
            return Resolution.found(candidates.get(0));
        }
        return Resolution.ambiguous(candidates);
    }

    /**
     * Reports the step that the search is at.
     */
    private static void report(@Nullable StageListener listener, @NonNull ResolverStage stage) {
        if (listener != null) {
            listener.onStage(stage);
        }
    }
}
