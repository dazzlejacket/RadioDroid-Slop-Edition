package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The rules of the tree of the folders that group the favourites.
 */
class FolderTreeBuilderTest {

    private static FolderTreeBuilder.FolderItem item(String id, String name, String parentId) {
        return new FolderTreeBuilder.FolderItem(id, name, parentId, 0);
    }

    private static List<String> ids(List<FolderTreeBuilder.Row> rows) {
        List<String> ids = new ArrayList<>();
        for (FolderTreeBuilder.Row row : rows) {
            ids.add(row.getId());
        }
        return ids;
    }

    private static List<Integer> depths(List<FolderTreeBuilder.Row> rows) {
        List<Integer> depths = new ArrayList<>();
        for (FolderTreeBuilder.Row row : rows) {
            depths.add(row.getDepth());
        }
        return depths;
    }

    @Test
    void aFlatListBecomesATree() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", null),
                item("b", "B", null),
                item("c", "C", "a")));

        assertEquals(2, builder.getRoots().size());
        assertEquals(2, builder.getVisibleRows().size());

        FolderTreeBuilder.Node root = builder.getNode("a");
        assertNotNull(root);
        assertTrue(root.hasChildren());
        assertEquals(1, root.getChildren().size());
        assertEquals("c", root.getChildren().get(0).getId());
        assertEquals("a", root.getChildren().get(0).getParentId());

        assertFalse(builder.getNode("b").hasChildren());
    }

    @Test
    void theVisibleRowsRespectTheCollapsedState() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", null),
                item("c", "C", "a"),
                item("d", "D", "c")));

        // the folders are collapsed at the beginning
        assertEquals(Collections.singletonList("a"), ids(builder.getVisibleRows()));

        builder.setExpanded("a", true);
        assertEquals(Arrays.asList("a", "c"), ids(builder.getVisibleRows()));

        builder.setExpanded("c", true);
        assertEquals(Arrays.asList("a", "c", "d"), ids(builder.getVisibleRows()));

        builder.setExpanded("a", false);
        assertEquals(Collections.singletonList("a"), ids(builder.getVisibleRows()));
    }

    @Test
    void togglingAFolderExpandsAndCollapsesIt() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Collections.singletonList(item("a", "A", null)));

        assertFalse(builder.isExpanded("a"));
        assertTrue(builder.toggleExpanded("a"));
        assertTrue(builder.isExpanded("a"));
        assertFalse(builder.toggleExpanded("a"));
        assertFalse(builder.isExpanded("a"));
    }

    @Test
    void theDepthOfTheRowsIsRight() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", null),
                item("b", "B", null),
                item("c", "C", "a"),
                item("d", "D", "c")));

        builder.expandAll();
        List<FolderTreeBuilder.Row> rows = builder.getVisibleRows();

        // a folder is followed by its children, before the next folder
        assertEquals(Arrays.asList("a", "c", "d", "b"), ids(rows));
        assertEquals(Arrays.asList(0, 1, 2, 0), depths(rows));
    }

    @Test
    void aFolderWithAnUnknownParentBecomesARoot() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", null),
                item("lost", "Lost", "does-not-exist")));

        List<FolderTreeBuilder.Row> rows = builder.getVisibleRows();

        assertEquals(2, rows.size());
        assertTrue(ids(rows).contains("lost"));
        assertEquals(0, rows.get(1).getDepth());
        assertNotNull(builder.getNode("lost"));
    }

    @Test
    void aFolderWithoutAParentIsARoot() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Collections.singletonList(item("a", "A", null)));

        assertEquals(1, builder.getRoots().size());
        assertEquals("a", builder.getRoots().get(0).getId());
    }

    @Test
    void aCycleDoesNotCauseAnEndlessLoop() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", "b"),
                item("b", "B", "a")));

        builder.expandAll();
        List<FolderTreeBuilder.Row> rows = builder.getVisibleRows();

        // both folders are there and the walk comes to an end
        assertEquals(2, rows.size());
        assertTrue(ids(rows).contains("a"));
        assertTrue(ids(rows).contains("b"));

        // the cycle is broken, so every folder has a parent at most once
        assertEquals(1, builder.getRoots().size());
    }

    @Test
    void aFolderThatIsItsOwnParentDoesNotBreakTheTree() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Collections.singletonList(item("a", "A", "a")));

        builder.expandAll();
        List<FolderTreeBuilder.Row> rows = builder.getVisibleRows();

        assertEquals(1, rows.size());
        assertEquals("a", rows.get(0).getId());
    }

    @Test
    void aFolderInACycleIsOnlyShownOnce() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", "b"),
                item("b", "B", "a"),
                item("c", "C", "a")));

        builder.expandAll();
        List<FolderTreeBuilder.Row> rows = builder.getVisibleRows();

        assertEquals(Arrays.asList("a", "b", "c"), ids(rows));
        assertEquals(1, Collections.frequency(ids(rows), "a"));
    }

    @Test
    void theFoldersAreSortedByTheirPositionAndTheirName() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                new FolderTreeBuilder.FolderItem("a", "Zulu", null, 2),
                new FolderTreeBuilder.FolderItem("b", "Alpha", null, 1),
                new FolderTreeBuilder.FolderItem("c", "Beta", null, 1)));

        assertEquals(Arrays.asList("b", "c", "a"), ids(builder.getVisibleRows()));
    }

    @Test
    void theSameFolderTwiceIsOnlyUsedOnce() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Arrays.asList(
                item("a", "A", null),
                item("a", "A again", null)));

        assertEquals(1, builder.getVisibleRows().size());
        assertEquals("A", builder.getNode("a").getName());
    }

    @Test
    void anEmptyListHasNoRows() {
        FolderTreeBuilder builder = new FolderTreeBuilder();
        builder.build(Collections.<FolderTreeBuilder.FolderItem>emptyList());

        assertTrue(builder.getVisibleRows().isEmpty());
        assertTrue(builder.getRoots().isEmpty());
    }
    @Test
    void aBranchContainsTheFolderAndEveryDescendantWithoutLooping() {
        List<FolderTreeBuilder.FolderItem> folders = Arrays.asList(
                item("root", "Root", null),
                item("child", "Child", "root"),
                item("grandchild", "Grandchild", "child"),
                item("other", "Other", null));

        assertEquals(new java.util.HashSet<>(Arrays.asList("root", "child", "grandchild")),
                FolderTreeBuilder.branchIds(folders, "root"));
        assertEquals(Collections.singleton("grandchild"),
                FolderTreeBuilder.branchIds(folders, "grandchild"));
    }

}
