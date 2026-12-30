package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

class FolderPickerPlanTest {

    @Test
    void pickerShowsTheTopLevelAndIndentsNestedFolders() {
        List<FolderPickerPlan.Entry> entries = FolderPickerPlan.entries(Arrays.asList(
                new FolderTreeBuilder.FolderItem("child", "Child", "root", 0),
                new FolderTreeBuilder.FolderItem("root", "Root", null, 0)), "No folder");

        assertEquals(3, entries.size());
        assertNull(entries.get(0).folderId);
        assertEquals("No folder", entries.get(0).label);
        assertEquals("root", entries.get(1).folderId);
        assertEquals("Root", entries.get(1).label);
        assertEquals("child", entries.get(2).folderId);
        assertEquals("    Child", entries.get(2).label);
    }
}
