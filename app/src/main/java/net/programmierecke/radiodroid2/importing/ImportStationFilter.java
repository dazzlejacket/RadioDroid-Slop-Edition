package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The filter of the preview of an import.
 *
 * <p>The user looks for a station by its name, by its category, by its
 * address, by its country and by its language - a playlist of many countries
 * is hard to look through otherwise. The text of the filter and the category
 * that is chosen belong together: a station is only shown when it matches
 * both of them.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class ImportStationFilter {

    private ImportStationFilter() {
    }

    /**
     * Whether the text of the filter is in the station.
     *
     * <p>An empty text matches every station, so that the preview shows
     * everything when the user did not write anything.</p>
     *
     * @param station the station of the preview.
     * @param needle  the text of the filter, may be null.
     * @return true when the station matches the text.
     */
    public static boolean matchesText(@NonNull ImportStation station, @Nullable String needle) {
        String wanted = normalize(needle);
        if (wanted.isEmpty()) {
            return true;
        }
        return contains(station.getDisplayName(), wanted)
                || contains(station.group, wanted)
                || contains(station.streamUrl, wanted)
                || contains(station.country, wanted)
                || contains(station.language, wanted);
    }

    /**
     * Whether the station belongs to the category.
     *
     * @param station  the station of the preview.
     * @param category the name of the category, or
     *                 {@link ImportCategoryFilter#ALL_CATEGORIES}.
     * @return true when the station belongs to the category.
     */
    public static boolean matchesCategory(@NonNull ImportStation station, @Nullable String category) {
        String wanted = category == null
                ? ImportCategoryFilter.ALL_CATEGORIES : category;
        if (ImportCategoryFilter.ALL_CATEGORIES.equals(wanted)) {
            return true;
        }
        return wanted.equals(ImportCategories.categoryName(station.group));
    }

    /**
     * Whether the station matches the text and the category.
     *
     * @param station  the station of the preview.
     * @param needle   the text of the filter, may be null.
     * @param category the name of the category, or
     *                 {@link ImportCategoryFilter#ALL_CATEGORIES}.
     * @return true when the station matches both of them.
     */
    public static boolean matches(@NonNull ImportStation station, @Nullable String needle,
                                  @Nullable String category) {
        return matchesText(station, needle) && matchesCategory(station, category);
    }

    /**
     * The stations of the catalogue that match the text and the category.
     *
     * @param catalogue the stations of the preview.
     * @param needle    the text of the filter, may be null.
     * @param category  the name of the category, or
     *                  {@link ImportCategoryFilter#ALL_CATEGORIES}.
     * @return the stations that are shown.
     */
    @NonNull
    public static List<ImportStation> filter(@NonNull List<ImportStation> catalogue,
                                             @Nullable String needle, @Nullable String category) {
        List<ImportStation> result = new ArrayList<>();
        for (ImportStation station : catalogue) {
            if (matches(station, needle, category)) {
                result.add(station);
            }
        }
        return result;
    }

    /**
     * Whether the text holds the needle.
     */
    private static boolean contains(@Nullable String text, @NonNull String needle) {
        if (text == null) {
            return false;
        }
        return text.toLowerCase(Locale.US).contains(needle);
    }

    /**
     * The text of the filter, ready to be looked for.
     */
    @NonNull
    private static String normalize(@Nullable String needle) {
        return needle == null ? "" : needle.trim().toLowerCase(Locale.US);
    }
}
