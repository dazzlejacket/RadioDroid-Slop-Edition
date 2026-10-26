package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * The categories of an import.
 *
 * <p>A playlist does not only hold stations, it holds categories of stations.
 * The {@code group-title} of an M3U entry and the {@code category_name} of an
 * Xtream stream are the name of such a category. The radio browser knows the
 * same kind of categories - the stations with the most votes, the stations
 * that changed lately and the stations that are heard the most.</p>
 *
 * <p>The categories become folders of the import, so that the stations of an
 * import can be browsed the way the playlist groups them, instead of lying in
 * one pile. They are never favourites of the user: the favourites of the
 * user are a thing of their own and an import does not touch them.</p>
 *
 * <p>The class is free of Android and of the database, so that every rule can
 * be checked in a unit test.</p>
 */
public final class ImportCategories {

    /** The category of the stations that have the most votes. */
    public static final String TOP_VOTE = "Top Vote";

    /** The category of the stations that changed lately. */
    public static final String CHANGED_LATELY = "Changed Lately";

    /** The category of the stations that are heard the most. */
    public static final String TOP_CLICK = "Top Click";

    /** The category of the stations that are heard right now. */
    public static final String CURRENTLY_HEARD = "Currently Heard";

    /**
     * The longest name a category may have.
     *
     * <p>A playlist can put anything into a group, and a very long name would
     * take the whole width of the tree of the folders.</p>
     */
    static final int MAX_NAME_LENGTH = 80;

    /** The part of the id of a folder that tells that it belongs to a category. */
    static final String CATEGORY_ID_PART = ":category:";

    private ImportCategories() {
    }

    /**
     * The name of the category of a station.
     *
     * <p>The name is cleaned up, so that the same category always has the
     * same name, whatever the playlist wrote into it. A station without a
     * category has none, and the empty string is returned for it.</p>
     *
     * @param group the group of the station, as the playlist wrote it.
     * @return the name of the category, or the empty string.
     */
    @NonNull
    public static String categoryName(@Nullable String group) {
        if (group == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(group.length());
        boolean spaceBefore = false;
        for (int i = 0; i < group.length() && builder.length() < MAX_NAME_LENGTH; i++) {
            char character = group.charAt(i);
            if (Character.isWhitespace(character)) {
                // The spaces around and in the group are not part of its name.
                spaceBefore = builder.length() > 0;
                continue;
            }
            if (spaceBefore) {
                builder.append(' ');
                spaceBefore = false;
            }
            builder.append(character);
        }
        return builder.toString();
    }

    /**
     * The id of the folder that holds the stations of a category.
     *
     * <p>The id is built from the folder of the source and from the name of
     * the category, so that the same category of the same source always goes
     * into the same folder. The categories of two sources stay apart, even
     * when they have the same name.</p>
     *
     * @param sourceFolderId the id of the folder of the source.
     * @param category       the name of the category.
     * @return the id of the folder of the category.
     */
    @NonNull
    public static String categoryFolderId(@NonNull String sourceFolderId, @NonNull String category) {
        return sourceFolderId + CATEGORY_ID_PART + UUID.nameUUIDFromBytes(
                ("radiodroid-import-category:" + category).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * Whether an id belongs to a folder that the import made for a category.
     *
     * <p>It is used to find out whether a station still sits where the import
     * put it, so that a station that the user moved into a folder of their
     * own is not moved back by the next import.</p>
     *
     * @param folderId      the id of the folder of the station.
     * @param sourceFolderId the id of the folder of the source.
     * @return true when the folder is one of the import.
     */
    public static boolean isFolderOfSource(@Nullable String folderId, @NonNull String sourceFolderId) {
        if (folderId == null) {
            return false;
        }
        return folderId.equals(sourceFolderId)
                || folderId.startsWith(sourceFolderId + CATEGORY_ID_PART);
    }
}
