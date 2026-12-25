package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tree of the folders that group the favourites.
 *
 * <p>The class knows nothing about the database and nothing about Android, so
 * that the rules of the tree can be tested without a device:</p>
 *
 * <ul>
 *   <li>A folder without a parent is a root of the tree.</li>
 *   <li>A folder whose parent is unknown is a root of the tree as well, so
 *       that a broken arrangement never hides a folder.</li>
 *   <li>A cycle of folders is broken at the folder with the smallest id, so
 *       that the walk over the tree always comes to an end.</li>
 * </ul>
 */
public class FolderTreeBuilder {

    /** A folder of the tree, without a dependency on the database. */
    public static class FolderItem {

        public final String id;
        public final String name;

        /** The folder this folder lives in, or null for a top level one. */
        @Nullable
        public final String parentId;

        /** The position of the folder among its siblings. */
        public final int sortOrder;

        public FolderItem(@NonNull String id, @NonNull String name,
                          @Nullable String parentId, int sortOrder) {
            this.id = id;
            this.name = name;
            this.parentId = parentId;
            this.sortOrder = sortOrder;
        }
    }

    /** A folder of the tree together with the folders below it. */
    public static class Node {

        private final FolderItem item;
        private final List<Node> children = new ArrayList<>();
        private boolean expanded;

        Node(@NonNull FolderItem item) {
            this.item = item;
        }

        @NonNull
        public FolderItem getItem() {
            return item;
        }

        @NonNull
        public String getId() {
            return item.id;
        }

        @NonNull
        public String getName() {
            return item.name;
        }

        @Nullable
        public String getParentId() {
            return item.parentId;
        }

        @NonNull
        public List<Node> getChildren() {
            return Collections.unmodifiableList(children);
        }

        public boolean hasChildren() {
            return !children.isEmpty();
        }

        public boolean isExpanded() {
            return expanded;
        }

        public void setExpanded(boolean expanded) {
            this.expanded = expanded;
        }

        void addChild(@NonNull Node child) {
            children.add(child);
        }

        /** Sorts the children of the folder. */
        void sortChildren() {
            sort(children);
        }
    }

    /** A row of the list: a folder and how deep it lies in the tree. */
    public static class Row {

        private final Node node;
        private final int depth;

        Row(@NonNull Node node, int depth) {
            this.node = node;
            this.depth = depth;
        }

        @NonNull
        public Node getNode() {
            return node;
        }

        /** The number of parents the folder has, 0 for a top level folder. */
        public int getDepth() {
            return depth;
        }

        @NonNull
        public String getId() {
            return node.getId();
        }

        @NonNull
        public String getName() {
            return node.getName();
        }

        public boolean hasChildren() {
            return node.hasChildren();
        }

        public boolean isExpanded() {
            return node.isExpanded();
        }
    }

    private final Map<String, Node> nodes = new HashMap<>();
    private final List<Node> roots = new ArrayList<>();

    /**
     * The folders that are expanded. The list survives a rebuild of the tree,
     * so that the tree does not close itself when the folders are read again.
     */
    private final Set<String> expandedIds = new HashSet<>();

    /**
     * Builds the tree from the flat list of the folders.
     *
     * <p>The list can hold the folders in any order, because the parents are
     * looked up by their id and not by their position.</p>
     */
    public void build(@NonNull List<FolderItem> folders) {
        nodes.clear();
        roots.clear();

        for (FolderItem item : folders) {
            if (item == null || item.id == null || item.id.isEmpty()) {
                continue;
            }
            if (nodes.containsKey(item.id)) {
                // the same folder twice: the first one wins
                continue;
            }
            Node node = new Node(item);
            node.setExpanded(expandedIds.contains(item.id));
            nodes.put(item.id, node);
        }

        Set<String> cycleBreaks = findCycleBreaks();

        for (Node node : nodes.values()) {
            String parentId = node.getParentId();
            if (parentId == null || parentId.isEmpty() || parentId.equals(node.getId())
                    || cycleBreaks.contains(node.getId())) {
                roots.add(node);
                continue;
            }

            Node parent = nodes.get(parentId);
            if (parent == null) {
                // the parent of the folder is unknown, so the folder is a root
                roots.add(node);
                continue;
            }

            parent.addChild(node);
        }

        sort(roots);
        for (Node node : nodes.values()) {
            node.sortChildren();
        }
    }


    /**
     * The ids of a folder and every folder below it. The walk remembers the
     * folders it has already seen, so a broken cycle cannot make it endless.
     */
    @NonNull
    public static Set<String> branchIds(@NonNull List<FolderItem> folders, @NonNull String rootId) {
        Map<String, List<String>> childrenByParent = new HashMap<>();
        for (FolderItem folder : folders) {
            String parent = folder.parentId == null ? "" : folder.parentId;
            List<String> children = childrenByParent.get(parent);
            if (children == null) {
                children = new ArrayList<>();
                childrenByParent.put(parent, children);
            }
            children.add(folder.id);
        }

        Set<String> result = new HashSet<>();
        List<String> pending = new ArrayList<>();
        pending.add(rootId);
        while (!pending.isEmpty()) {
            String current = pending.remove(pending.size() - 1);
            if (!result.add(current)) {
                continue;
            }
            List<String> children = childrenByParent.get(current);
            if (children != null) {
                pending.addAll(children);
            }
        }
        return result;
    }

    /**
     * The rows of the tree that are visible right now.
     *
     * <p>A folder is followed by its children when it is expanded. A folder
     * that is collapsed hides everything below it.</p>
     */
    @NonNull
    public List<Row> getVisibleRows() {
        List<Row> rows = new ArrayList<>();
        Set<String> path = new HashSet<>();

        for (Node root : roots) {
            appendRows(root, 0, path, rows);
        }

        return rows;
    }

    /**
     * Fills the list with the rows of a folder and of its children.
     *
     * @param path the folders that lead to the folder, used to break a cycle
     */
    private void appendRows(@NonNull Node node, int depth, @NonNull Set<String> path,
                            @NonNull List<Row> rows) {
        if (!path.add(node.getId())) {
            // the folder is already on the way here: a cycle must not make the
            // walk over the tree endless
            return;
        }

        rows.add(new Row(node, depth));

        if (node.isExpanded()) {
            for (Node child : node.getChildren()) {
                appendRows(child, depth + 1, path, rows);
            }
        }

        path.remove(node.getId());
    }

    /** True when the folder is expanded. */
    public boolean isExpanded(@NonNull String id) {
        Node node = nodes.get(id);
        return node != null && node.isExpanded();
    }

    /** Expands or collapses a folder. */
    public void setExpanded(@NonNull String id, boolean expanded) {
        if (expanded) {
            expandedIds.add(id);
        } else {
            expandedIds.remove(id);
        }

        Node node = nodes.get(id);
        if (node != null) {
            node.setExpanded(expanded);
        }
    }

    /**
     * Expands a collapsed folder and collapses an expanded one.
     *
     * @return the new state of the folder
     */
    public boolean toggleExpanded(@NonNull String id) {
        boolean expanded = !isExpanded(id);
        setExpanded(id, expanded);
        return expanded;
    }

    /** Expands every folder of the tree. */
    public void expandAll() {
        expandedIds.clear();
        expandedIds.addAll(nodes.keySet());
        for (Node node : nodes.values()) {
            node.setExpanded(true);
        }
    }

    /** Collapses every folder of the tree. */
    public void collapseAll() {
        expandedIds.clear();
        for (Node node : nodes.values()) {
            node.setExpanded(false);
        }
    }

    /** The folder with the given id, or null when the tree does not hold it. */
    @Nullable
    public Node getNode(@NonNull String id) {
        return nodes.get(id);
    }

    /** The top level folders of the tree. */
    @NonNull
    public List<Node> getRoots() {
        return Collections.unmodifiableList(roots);
    }

    /**
     * The folders that lie in a cycle of parents.
     *
     * @return the ids of the folders that break the cycle
     */
    @NonNull
    private Set<String> findCycleBreaks() {
        Set<String> cycleBreaks = new HashSet<>();

        for (Node node : nodes.values()) {
            if (!isInCycle(node)) {
                continue;
            }

            String smallest = null;
            for (String member : collectCycle(node)) {
                if (smallest == null || member.compareTo(smallest) < 0) {
                    smallest = member;
                }
            }
            if (smallest != null) {
                cycleBreaks.add(smallest);
            }
        }

        return cycleBreaks;
    }

    /**
     * True when the parents of the folder lead back to the folder itself.
     */
    private boolean isInCycle(@NonNull Node node) {
        Set<String> visited = new HashSet<>();
        String current = node.getItem().parentId;

        while (current != null && !current.isEmpty()) {
            if (current.equals(node.getId())) {
                return true;
            }
            if (!visited.add(current)) {
                // the cycle lies above the folder, but the folder is not part
                // of it
                return false;
            }
            Node parent = nodes.get(current);
            if (parent == null) {
                return false;
            }
            current = parent.getItem().parentId;
        }

        return false;
    }

    /**
     * The folders of the cycle the folder is part of.
     */
    @NonNull
    private Set<String> collectCycle(@NonNull Node node) {
        Set<String> cycle = new HashSet<>();
        String current = node.getId();

        while (cycle.add(current)) {
            Node parent = parentOf(current);
            if (parent == null) {
                break;
            }
            current = parent.getId();
        }

        return cycle;
    }

    /**
     * The parent of a folder, or null when the parent is unknown.
     */
    @Nullable
    private Node parentOf(@NonNull String id) {
        Node node = nodes.get(id);
        if (node == null) {
            return null;
        }
        String parentId = node.getItem().parentId;
        if (parentId == null || parentId.isEmpty()) {
            return null;
        }
        return nodes.get(parentId);
    }

    /**
     * Sorts the folders by their position and by their name.
     */
    private static void sort(@NonNull List<Node> list) {
        Collections.sort(list, new Comparator<Node>() {
            @Override
            public int compare(Node first, Node second) {
                if (first.getItem().sortOrder != second.getItem().sortOrder) {
                    return Integer.compare(first.getItem().sortOrder, second.getItem().sortOrder);
                }
                int byName = first.getName().compareToIgnoreCase(second.getName());
                if (byName != 0) {
                    return byName;
                }
                return first.getId().compareTo(second.getId());
            }
        });
    }
}
