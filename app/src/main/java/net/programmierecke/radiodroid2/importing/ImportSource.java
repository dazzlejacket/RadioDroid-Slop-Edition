package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.UnsupportedEncodingException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLDecoder;
import java.util.UUID;

/**
 * The source of an import.
 *
 * <p>Every source gets a folder of its own under the folder of the imported
 * playlists. The id of that folder is built from the source, so that a
 * playlist that is imported again goes into the folder that it already has
 * and does not make a second one.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a
 * unit test.</p>
 */
public final class ImportSource {

    /** The id of the folder that holds the folders of the imported playlists. */
    public static final String ROOT_FOLDER_ID = "imported-playlists";

    /** The name of the folder that holds the folders of the imported playlists. */
    public static final String ROOT_FOLDER_NAME = "Imported Playlists";

    /** The name that is used when the source has no name of its own. */
    private static final String UNKNOWN_NAME = "Playlist";

    /** The key that tells the sources apart. */
    private final String key;

    /** The name of the folder of the source. */
    private final String name;

    private ImportSource(@NonNull String key, @NonNull String name) {
        this.key = key;
        this.name = name;
    }

    /**
     * A playlist that was read from a file.
     *
     * @param uri the address of the file, as the picker gave it.
     * @return the source of the playlist.
     */
    @NonNull
    public static ImportSource ofFile(@Nullable String uri) {
        String address = uri == null ? "" : uri.trim();
        return new ImportSource("file:" + address, fileName(address));
    }

    /**
     * A playlist that was read from the web.
     *
     * @param url the address of the playlist.
     * @return the source of the playlist.
     */
    @NonNull
    public static ImportSource ofUrl(@Nullable String url) {
        String address = url == null ? "" : url.trim();
        return new ImportSource("url:" + address, urlName(address));
    }

    /**
     * The channels of an Xtream Codes server.
     *
     * <p>The name of the folder is the name of the server. The account is
     * part of the key, so that two accounts of the same server do not end up
     * in the same folder.</p>
     *
     * @param url  the address of the server.
     * @param user the name of the account.
     * @return the source of the channels.
     */
    @NonNull
    public static ImportSource ofXtream(@Nullable String url, @Nullable String user) {
        String address = url == null ? "" : url.trim();
        String account = user == null ? "" : user.trim();
        return new ImportSource("xtream:" + hostOf(address) + "|" + account, hostOf(address));
    }

    /**
     * The top categories of the radio browser.
     *
     * <p>The stations of the categories go into one folder, and every
     * category gets a folder of its own under it.</p>
     *
     * @return the source of the categories.
     */
    @NonNull
    public static ImportSource ofRadioBrowserCategories() {
        return new ImportSource("radiobrowser:categories", "Top Categories");
    }

    /**
     * The key that tells the sources apart.
     *
     * <p>The same source always has the same key.</p>
     */
    @NonNull
    public String getKey() {
        return key;
    }

    /**
     * The name of the folder of the source.
     */
    @NonNull
    public String getName() {
        return name;
    }

    /**
     * Whether the radio browser is asked about the stations of this source.
     *
     * <p>A playlist that comes from a file or from the web knows a station
     * often only by its name and by its address, and the radio browser knows
     * much more about it. The channels of an Xtream account and the
     * categories of the radio browser come from the radio browser itself, so
     * it is not asked about them again.</p>
     *
     * @return true when the radio browser is asked about the stations.
     */
    public boolean needsEnrichment() {
        return key.startsWith("file:") || key.startsWith("url:");
    }

    /**
     * The id of the folder that holds the stations of the source.
     *
     * <p>The id is built from the key of the source, so that the same
     * source always goes into the same folder.</p>
     */
    @NonNull
    public String getFolderId() {
        return ROOT_FOLDER_ID + ":" + UUID.nameUUIDFromBytes(
                ("radiodroid-import-source:" + key).getBytes()).toString();
    }

    /**
     * The id of the folder that holds the folders of the imported playlists.
     */
    @NonNull
    public String getRootFolderId() {
        return ROOT_FOLDER_ID;
    }

    /**
     * The name of the file of an address.
     */
    @NonNull
    private static String fileName(@NonNull String address) {
        String withoutQuery = address;
        int question = withoutQuery.indexOf('?');
        if (question > 0) {
            withoutQuery = withoutQuery.substring(0, question);
        }
        // The name is behind the last slash. The address is read first, since
        // the slashes of the name itself can be written as %2F.
        String decoded = decode(withoutQuery).trim();
        int slash = decoded.lastIndexOf('/');
        String name = slash >= 0 ? decoded.substring(slash + 1) : decoded;
        name = name.trim();
        return name.isEmpty() ? UNKNOWN_NAME : name;
    }

    /**
     * The name of a playlist that was read from the web.
     *
     * <p>The name is the name of the server and the path of the playlist, so
     * that the user can tell the playlists of a server apart.</p>
     */
    @NonNull
    private static String urlName(@NonNull String address) {
        if (address.isEmpty()) {
            return UNKNOWN_NAME;
        }
        try {
            URL url = new URL(address);
            String host = url.getHost();
            String path = url.getPath();
            String name = host + path;
            return name.trim().isEmpty() ? UNKNOWN_NAME : name;
        } catch (MalformedURLException e) {
            return address;
        }
    }

    /**
     * The name of the server of an address.
     */
    @NonNull
    private static String hostOf(@NonNull String address) {
        if (address.isEmpty()) {
            return UNKNOWN_NAME;
        }
        try {
            URL url = new URL(address);
            String host = url.getHost();
            return host == null || host.trim().isEmpty() ? address : host;
        } catch (MalformedURLException e) {
            return address;
        }
    }

    /**
     * Reads the escaped characters of a name.
     */
    @NonNull
    private static String decode(@NonNull String name) {
        try {
            return URLDecoder.decode(name, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return name;
        }
    }
}
