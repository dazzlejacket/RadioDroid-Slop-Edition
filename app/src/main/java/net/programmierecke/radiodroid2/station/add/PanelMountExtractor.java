package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads the addresses of the streams out of the answer of a panel of a
 * server of streams.
 *
 * <p>A panel does not serve the sound of a station. It serves the list of
 * the streams that the server carries, and it names the address of every
 * one of them. The panel of an azuracast names the mounts of the streams,
 * the panel of an icecast names them in the field of the source, and the
 * panel of a shoutcast names them in the list of the streams.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class PanelMountExtractor {

    private PanelMountExtractor() {
    }

    /**
     * Reads the addresses of the streams out of the answer of a panel.
     *
     * @param body    the text of the answer of the panel, may be null.
     * @param baseUrl the address of the panel, used to make the relative
     *                addresses whole. May be null.
     * @return the addresses of the streams, without the ones that are twice.
     */
    @NonNull
    public static List<String> mountsOf(@Nullable String body, @Nullable String baseUrl) {
        Set<String> found = new LinkedHashSet<>();
        if (body == null || body.trim().isEmpty()) {
            return new ArrayList<>();
        }
        String text = body.trim();
        if (text.startsWith("{") || text.startsWith("[")) {
            // The answer of a panel may be a list of the stations and not only
            // one station.
            readJson(text, baseUrl, found);
        } else if (text.startsWith("<")) {
            readXml(text, baseUrl, found);
        }
        return new ArrayList<>(found);
    }

    /**
     * Reads the addresses of the streams out of a document in JSON.
     *
     * <p>The shape of the answer of an azuracast is a list of the stations
     * with their mounts, the shape of the answer of an icecast is the source
     * of the stream, and the shape of the answer of a shoutcast is the list
     * of the streams. All three are read.</p>
     */
    private static void readJson(@NonNull String body, @Nullable String baseUrl, @NonNull Set<String> found) {
        try {
            Object root = new org.json.JSONTokener(body).nextValue();
            if (root instanceof JSONArray) {
                JSONArray rows = (JSONArray) root;
                for (int i = 0; i < rows.length(); i++) {
                    Object row = rows.opt(i);
                    if (row instanceof JSONObject) {
                        readStation((JSONObject) row, baseUrl, found);
                    }
                }
                return;
            }
            if (root instanceof JSONObject) {
                JSONObject object = (JSONObject) root;
                // The answer of an azuracast holds the station under its own
                // name, and the answer of an icecast holds the source under
                // the name of the server.
                Object station = object.opt("station");
                if (station instanceof JSONObject) {
                    readStation((JSONObject) station, baseUrl, found);
                }
                Object icecast = object.opt("icestats");
                if (icecast instanceof JSONObject) {
                    readIcecast((JSONObject) icecast, baseUrl, found);
                }
                Object streams = object.opt("streams");
                if (streams instanceof JSONArray) {
                    readShoutcast((JSONArray) streams, baseUrl, found);
                }
                Object source = object.opt("source");
                if (source instanceof JSONObject) {
                    readIcecastSource((JSONObject) source, baseUrl, found);
                }
                // A single station without a wrapper.
                if (object.has("mounts") || object.has("listen_url")) {
                    readStation(object, baseUrl, found);
                }
            }
        } catch (Exception e) {
            // A panel that cannot be read names no stream.
        }
    }

    /**
     * Reads the mounts of one station of an azuracast.
     *
     * <p>A station may be wrapped in an object of its own, as the answer of
     * an azuracast that lists more than one station does.</p>
     */
    private static void readStation(@NonNull JSONObject station, @Nullable String baseUrl, @NonNull Set<String> found) {
        Object wrapped = station.opt("station");
        if (wrapped instanceof JSONObject) {
            readStation((JSONObject) wrapped, baseUrl, found);
        }
        add(found, station.optString("listen_url"), baseUrl);
        add(found, station.optString("hls_url"), baseUrl);
        JSONArray mounts = station.optJSONArray("mounts");
        if (mounts != null) {
            for (int i = 0; i < mounts.length(); i++) {
                JSONObject mount = mounts.optJSONObject(i);
                if (mount == null) {
                    continue;
                }
                add(found, mount.optString("url"), baseUrl);
            }
        }
    }

    /**
     * Reads the source of an icecast.
     */
    private static void readIcecast(@NonNull JSONObject icestats, @Nullable String baseUrl, @NonNull Set<String> found) {
        Object source = icestats.opt("source");
        if (source instanceof JSONArray) {
            JSONArray sources = (JSONArray) source;
            for (int i = 0; i < sources.length(); i++) {
                Object one = sources.opt(i);
                if (one instanceof JSONObject) {
                    readIcecastSource((JSONObject) one, baseUrl, found);
                }
            }
            return;
        }
        if (source instanceof JSONObject) {
            readIcecastSource((JSONObject) source, baseUrl, found);
        }
    }

    /**
     * Reads the address of one source of an icecast.
     */
    private static void readIcecastSource(@NonNull JSONObject source, @Nullable String baseUrl, @NonNull Set<String> found) {
        add(found, source.optString("listenurl"), baseUrl);
    }

    /**
     * Reads the list of the streams of a shoutcast.
     */
    private static void readShoutcast(@NonNull JSONArray streams, @Nullable String baseUrl, @NonNull Set<String> found) {
        for (int i = 0; i < streams.length(); i++) {
            JSONObject stream = streams.optJSONObject(i);
            if (stream == null) {
                continue;
            }
            add(found, stream.optString("listenurl"), baseUrl);
            // The shoutcast writes the path of the stream without the name
            // of the server. It is of no use without the name of the server.
            String path = stream.optString("streampath");
            if (!path.isEmpty() && baseUrl != null && !baseUrl.isEmpty()) {
                String origin = StationUrlResolver.originOf(baseUrl);
                if (!origin.isEmpty()) {
                    add(found, origin + path, baseUrl);
                }
            }
        }
    }

    /**
     * Reads the addresses of the streams out of a document in XML.
     *
     * <p>The panel of an icecast may answer in XML instead of in JSON.</p>
     */
    private static void readXml(@NonNull String body, @Nullable String baseUrl, @NonNull Set<String> found) {
        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            org.w3c.dom.Document document = factory.newDocumentBuilder()
                    .parse(new org.xml.sax.InputSource(new java.io.StringReader(body)));
            org.w3c.dom.NodeList sources = document.getElementsByTagName("source");
            for (int i = 0; i < sources.getLength(); i++) {
                org.w3c.dom.Element source = (org.w3c.dom.Element) sources.item(i);
                add(found, source.getAttribute("listenurl"), baseUrl);
            }
        } catch (Exception e) {
            // A panel that cannot be read names no stream.
        }
    }

    /**
     * Adds an address to the list, when it is one that may be a stream.
     */
    private static void add(@NonNull Set<String> found, @Nullable String address, @Nullable String baseUrl) {
        if (address == null || address.trim().isEmpty()) {
            return;
        }
        String resolved = PageStreamExtractor.resolve(address.trim(), baseUrl);
        if (resolved.isEmpty()) {
            return;
        }
        if (!PageStreamExtractor.isStreamAddress(resolved)) {
            return;
        }
        found.add(resolved);
    }

    /**
     * Whether the address of a panel is one that the app may ask.
     *
     * @param url the address to look at.
     * @return true when the address may be asked.
     */
    public static boolean isPanelAddress(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("/api/nowplaying")
                || lower.contains("/status-json.xsl")
                || lower.contains("/statistics");
    }
}
