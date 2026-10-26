package net.programmierecke.radiodroid2.service;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;

/**
 * The identifiers of the browse tree of the Android Auto client.
 *
 * <p>The car sends an identifier back for every node that the user opens and
 * for every station that the user taps. The identifier therefore has to carry
 * everything that is needed to answer the request: the name of the list, the
 * page of the list and the uuid of the station.</p>
 *
 * <p>The older versions of the app used one single prefix
 * ({@code __HISTORY__|}) for every station, no matter where it came from.
 * That made it impossible to tell a favourite from a station of a genre, and
 * the list that was built last replaced the list before it. The scheme of
 * this class gives every kind of node its own prefix, so the tree can grow
 * without breaking the ids that the car already holds.</p>
 *
 * <p>A page of a list is a node of its own: it carries the number of the
 * page and the identifier of the list that it belongs to. The free text that
 * the user chooses - the name of a genre, the id of a folder - is encoded, so
 * a separator inside of it can never be mistaken for one.</p>
 *
 * <p>The class has no Android dependency, so the scheme can be checked in a
 * unit test.</p>
 */
public final class AutoBrowseIds {

    /** The root of the tree. */
    public static final String ROOT = "__ROOT__";

    /** The favourites of the user. */
    public static final String FAVORITES = "__FAVORITES__";

    /** The stations that the user played. */
    public static final String HISTORY = "__HISTORY__";

    /** The stations that were played the last time. */
    public static final String RECENT = "__RECENT__";

    /** The stations with the most clicks of the radio browser. */
    public static final String TOP = "__TOP__";

    /** The genres of the radio browser. */
    public static final String GENRES = "__GENRES__";

    /** The stations of one genre. */
    public static final String GENRE = "__GENRE__";

    /** The folders of the favourites. */
    public static final String FOLDERS = "__FOLDERS__";

    /** The stations of one folder. */
    public static final String FOLDER = "__FOLDER__";

    /** The result of a search. */
    public static final String SEARCH = "__SEARCH__";

    /** The node that holds the next page of a list. */
    public static final String MORE = "__MORE__";

    /** A page of a list. */
    public static final String PAGE = "__PAGE__";

    /** A station that can be played. */
    public static final String STATION = "__STATION__";

    /**
     * The separator between the parts of an identifier.
     */
    private static final char SEPARATOR = '|';

    /**
     * The separator inside of a page identifier. The encoded free text never
     * contains it, so it can never be mistaken for something else.
     */
    private static final char PAGE_MARKER = '~';

    /**
     * The prefix that the older versions of the app used for every station.
     *
     * <p>The car can still hold a list that an older version of the app built,
     * so the identifier has to be understood as well - otherwise a tap on
     * such a station does nothing.</p>
     */
    private static final String LEGACY_STATION_PREFIX = HISTORY + SEPARATOR;

    private AutoBrowseIds() {
    }

    /**
     * The identifier of a station that can be played.
     */
    public static String station(@NonNull String uuid) {
        return STATION + SEPARATOR + uuid;
    }

    /**
     * The uuid of the station that an identifier stands for.
     *
     * @return the uuid, or null when the identifier does not stand for a
     *         station.
     */
    @Nullable
    public static String stationUuid(@Nullable String mediaId) {
        if (mediaId == null) {
            return null;
        }

        String uuid = null;
        if (mediaId.startsWith(STATION + SEPARATOR)) {
            uuid = mediaId.substring((STATION + SEPARATOR).length());
        } else if (mediaId.startsWith(LEGACY_STATION_PREFIX)) {
            uuid = mediaId.substring(LEGACY_STATION_PREFIX.length());
        }

        if (uuid == null || uuid.isEmpty()) {
            return null;
        }
        return uuid;
    }

    /**
     * Whether an identifier stands for a station that can be played.
     */
    public static boolean isStation(@Nullable String mediaId) {
        return stationUuid(mediaId) != null;
    }

    /**
     * The identifier of the n-th page of a list.
     *
     * <p>The first page of a list is the list itself, so the list keeps its
     * identifier and only the further pages get a number.</p>
     */
    public static String page(@NonNull String base, int page) {
        if (page <= 0) {
            return base;
        }
        return PAGE + PAGE_MARKER + page + PAGE_MARKER + base;
    }

    /**
     * The page that an identifier stands for.
     *
     * @return the page, 0 when the identifier is the first page of its list.
     */
    public static int pageOf(@Nullable String mediaId) {
        if (mediaId == null || !mediaId.startsWith(PAGE + PAGE_MARKER)) {
            return 0;
        }
        int end = mediaId.indexOf(PAGE_MARKER, (PAGE + PAGE_MARKER).length());
        if (end < 0) {
            return 0;
        }
        try {
            int page = Integer.parseInt(mediaId.substring((PAGE + PAGE_MARKER).length(), end));
            return page > 0 ? page : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The identifier of the list that a page belongs to.
     */
    public static String baseOf(@NonNull String mediaId) {
        if (!mediaId.startsWith(PAGE + PAGE_MARKER)) {
            return mediaId;
        }
        int end = mediaId.indexOf(PAGE_MARKER, (PAGE + PAGE_MARKER).length());
        if (end < 0) {
            return mediaId;
        }
        return mediaId.substring(end + 1);
    }

    /**
     * The identifier of the node that holds the next page of a list.
     */
    public static String more(@NonNull String target) {
        return MORE + SEPARATOR + target;
    }

    /**
     * The list that a "more" node continues.
     *
     * @return the identifier of the next page, or null when the identifier
     *         does not stand for a "more" node.
     */
    @Nullable
    public static String moreTarget(@Nullable String mediaId) {
        if (mediaId == null || !mediaId.startsWith(MORE + SEPARATOR)) {
            return null;
        }
        String target = mediaId.substring((MORE + SEPARATOR).length());
        return target.isEmpty() ? null : target;
    }

    /**
     * The identifier of the list of the stations of a genre.
     */
    public static String genre(@NonNull String name) {
        return GENRE + SEPARATOR + encode(name);
    }

    /**
     * The name of the genre that an identifier stands for.
     *
     * @return the name, or null when the identifier does not stand for a
     *         genre.
     */
    @Nullable
    public static String genreName(@Nullable String mediaId) {
        if (mediaId == null) {
            return null;
        }
        String base = baseOf(mediaId);
        if (!base.startsWith(GENRE + SEPARATOR)) {
            return null;
        }
        return decode(base.substring((GENRE + SEPARATOR).length()));
    }

    /**
     * The identifier of the list of the stations of a folder.
     */
    public static String folder(@NonNull String folderId) {
        return FOLDER + SEPARATOR + encode(folderId);
    }

    /**
     * The id of the folder that an identifier stands for.
     *
     * @return the id, or null when the identifier does not stand for a
     *         folder.
     */
    @Nullable
    public static String folderId(@Nullable String mediaId) {
        if (mediaId == null) {
            return null;
        }
        String base = baseOf(mediaId);
        if (!base.startsWith(FOLDER + SEPARATOR)) {
            return null;
        }
        return decode(base.substring((FOLDER + SEPARATOR).length()));
    }

    /**
     * Encodes a free text so that it can be a part of an identifier.
     */
    public static String encode(@NonNull String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }

    /**
     * Decodes a free text that was encoded for an identifier.
     */
    public static String decode(@NonNull String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        } catch (IllegalArgumentException e) {
            return value;
        }
    }
}
