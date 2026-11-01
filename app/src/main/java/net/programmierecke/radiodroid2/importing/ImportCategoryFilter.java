package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The categories of the stations of the preview of an import.
 *
 * <p>A playlist holds the stations of many categories. The user wants to
 * narrow the preview down to one of them, so that the stations of a category
 * can be looked at and picked at once. The name of a category is the one that
 * {@link ImportCategories#categoryName(String)} gives, so that the preview and
 * the folders of the import always call the same category by the same name.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class ImportCategoryFilter {

    /**
     * The name that stands for every category.
     *
     * <p>It is the empty string, because a station without a category has
     * none - the empty string is the name of that category as well. The entry
     * for all the categories is therefore the one that is not a category of
     * any station.</p>
     */
    public static final String ALL_CATEGORIES = "";

    private ImportCategoryFilter() {
    }

    /**
     * The names of the categories of the catalogue.
     *
     * <p>The names come in the order of the playlist, so that the chooser of
     * the screen shows the categories the way the playlist groups them. A
     * category that is written in two ways is one category, because the name
     * of a category is cleaned up before it is compared.</p>
     *
     * @param catalogue the stations of the preview.
     * @return the names of the categories, without the entry for all of them.
     */
    @NonNull
    public static List<String> names(@NonNull List<ImportStation> catalogue) {
        Set<String> found = new LinkedHashSet<>();
        for (ImportStation station : catalogue) {
            String category = ImportCategories.categoryName(station.group);
            if (!category.isEmpty()) {
                found.add(category);
            }
        }
        return new ArrayList<>(found);
    }

    /**
     * The entries of the chooser of the screen.
     *
     * <p>The entry for all the categories comes first, so that the preview
     * shows everything when the screen is opened.</p>
     *
     * @param catalogue the stations of the preview.
     * @param allLabel  the text of the entry for all the categories.
     * @return the entries of the chooser.
     */
    @NonNull
    public static List<String> entries(@NonNull List<ImportStation> catalogue, @NonNull String allLabel) {
        List<String> entries = new ArrayList<>();
        entries.add(allLabel);
        entries.addAll(names(catalogue));
        return entries;
    }

    /**
     * The stations of one category.
     *
     * <p>Every station of the catalogue belongs to the entry for all the
     * categories, so that this entry stands for the whole preview.</p>
     *
     * @param catalogue the stations of the preview.
     * @param category  the name of the category, or {@link #ALL_CATEGORIES}.
     * @return the stations of the category.
     */
    @NonNull
    public static List<ImportStation> ofCategory(@NonNull List<ImportStation> catalogue,
                                                  @Nullable String category) {
        List<ImportStation> result = new ArrayList<>();
        String wanted = category == null ? ALL_CATEGORIES : category;
        for (ImportStation station : catalogue) {
            if (ALL_CATEGORIES.equals(wanted)
                    || wanted.equals(ImportCategories.categoryName(station.group))) {
                result.add(station);
            }
        }
        return result;
    }

    /**
     * How many stations of the catalogue belong to the category.
     *
     * @param catalogue the stations of the preview.
     * @param category  the name of the category, or {@link #ALL_CATEGORIES}.
     * @return the number of the stations of the category.
     */
    public static int count(@NonNull List<ImportStation> catalogue, @Nullable String category) {
        return ofCategory(catalogue, category).size();
    }
}
