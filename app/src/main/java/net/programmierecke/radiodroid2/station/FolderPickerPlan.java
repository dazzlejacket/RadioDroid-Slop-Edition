package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The rows of the dialog that chooses the folder of a station.
 *
 * <p>The tree is flattened with its parents before its children. The depth is
 * part of the label, because the dialog itself is only a list of text.</p>
 */
public final class FolderPickerPlan {

    public static final class Entry {
        @Nullable
        public final String folderId;
        @NonNull
        public final String label;

        Entry(@Nullable String folderId, @NonNull String label) {
            this.folderId = folderId;
            this.label = label;
        }
    }

    private FolderPickerPlan() {
    }

    /** The rows of the picker, starting with the favourites without a folder. */
    @NonNull
    public static List<Entry> entries(@NonNull List<FolderTreeBuilder.FolderItem> folders,
                                      @NonNull String topLevelLabel) {
        List<Entry> result = new ArrayList<>();
        result.add(new Entry(null, topLevelLabel));

        FolderTreeBuilder tree = new FolderTreeBuilder();
        tree.build(folders);
        tree.expandAll();
        for (FolderTreeBuilder.Row row : tree.getVisibleRows()) {
            StringBuilder label = new StringBuilder();
            for (int i = 0; i < row.getDepth(); i++) {
                label.append("    ");
            }
            label.append(row.getName());
            result.add(new Entry(row.getId(), label.toString()));
        }
        return result;
    }
}
