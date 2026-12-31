package net.programmierecke.radiodroid2.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java filter for Tags, Countries, and Languages lists so users can
 * search categories instantly without scrolling through thousands of items.
 */
public final class CategoryFilter {

    private CategoryFilter() {
    }

    @NonNull
    public static ArrayList<DataCategory> filter(@NonNull List<DataCategory> all, @Nullable String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return new ArrayList<>(all);
        }
        ArrayList<DataCategory> prefixMatches = new ArrayList<>();
        ArrayList<DataCategory> containsMatches = new ArrayList<>();
        for (DataCategory cat : all) {
            if (cat == null) continue;
            String name = cat.Name == null ? "" : cat.Name.toLowerCase(Locale.ROOT);
            String label = cat.Label == null ? "" : cat.Label.toLowerCase(Locale.ROOT);
            if (name.startsWith(q) || label.startsWith(q)) {
                prefixMatches.add(cat);
            } else if (name.contains(q) || label.contains(q)) {
                containsMatches.add(cat);
            }
        }
        prefixMatches.addAll(containsMatches);
        return prefixMatches;
    }
}
