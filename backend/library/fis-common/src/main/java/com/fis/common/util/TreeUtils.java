package com.fis.common.util;

import com.fis.common.model.TreeData;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 04/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TreeUtils {
    
    /**
     * Build a forest (multiple roots) from a flat list.
     * Keep insertion order for siblings.
     */
    public static <I, T extends TreeData<I>> List<T> toForest(List<T> flat) {
        return toForest(flat, null);
    }
    
    /**
     * Build a forest (multiple roots) from a flat list with sibling sorting.
     *
     * @param flat              flat nodes
     * @param siblingComparator comparator for siblings (null = keep input order)
     */
    public static <I, T extends TreeData<I>> List<T> toForest(List<T> flat,
                                                              Comparator<T> siblingComparator) {
        if (flat == null || flat.isEmpty()) {
            return Collections.emptyList();
        }
        
        Map<I, T> byId = indexById(flat);
        Map<I, List<T>> childrenByParent = groupChildrenByParent(byId);
        List<T> roots = findRoots(byId);
        
        attachChildren(byId, childrenByParent, siblingComparator);
        assignLevels(roots);
        sortIfNeeded(roots, siblingComparator);
        
        return roots;
    }
    
    /**
     * Build a forest WITHOUT mutating the input list.
     *
     * @param flat              original flat nodes (will NOT be mutated)
     * @param siblingComparator comparator for siblings (null = keep input order)
     * @param <I>               id type
     * @param <T>               node type (Serializable + TreeData)
     * @return a forest built from cloned nodes
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toForestCloned(
            List<T> flat,
            Comparator<T> siblingComparator) {
        if (flat == null || flat.isEmpty()) {
            return Collections.emptyList();
        }
        
        List<T> clones = cloneAndReset(flat);
        return toForest(clones, siblingComparator);
    }
    
    /**
     * Build a forest WITHOUT mutating the input list.
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toForestCloned(List<T> flat) {
        return toForestCloned(flat, null);
    }
    
    /**
     * Flatten a forest (pre-order).
     */
    public static <I, T extends TreeData<I>> List<T> flatten(List<T> forest) {
        if (forest == null || forest.isEmpty()) {
            return Collections.emptyList();
        }
        
        List<T> out = new ArrayList<>();
        Deque<T> stack = new ArrayDeque<>(forest);
        while (!stack.isEmpty()) {
            T cur = stack.pollFirst();
            out.add(cur);
            List<T> kids = cur.getChildrenTyped();
            if (kids != null && !kids.isEmpty()) {
                // Push children in natural order
                for (int i = 0; i < kids.size(); i++) {
                    stack.addFirst(kids.get(kids.size() - 1 - i));
                }
            }
        }
        
        return out;
    }
    
    /**
     * Flatten a forest (pre-order) and strip children on each visited node.
     * <p><b>Side-effect:</b> This method mutates nodes by clearing their children.</p>
     */
    public static <I, T extends TreeData<I>> List<T> flattenAndStripChildren(List<T> forest) {
        List<T> flat = flatten(forest);
        for (T n : flat) {
            n.setChildren(Collections.emptyList());
        }
        return flat;
    }
    
    /**
     * Build a single-root tree if your model uses a known root ID.
     * If the root is missing, falls back to a forest.
     */
    public static <I, T extends TreeData<I>> List<T> toTree(List<T> flat, I rootId) {
        return toTree(flat, rootId, null);
    }
    
    /**
     * Build a single-root tree if your model uses a known root ID.
     * If the root is missing, falls back to a forest.
     */
    public static <I, T extends TreeData<I>> List<T> toTree(List<T> flat,
                                                            I rootId,
                                                            Comparator<T> siblingComparator) {
        List<T> forest = toForest(flat, siblingComparator);
        if (rootId == null) {
            return forest;
        }
        
        // Find that root in the forest; if found, return singleton list.
        for (T r : forest) {
            if (Objects.equals(rootId, r.getNodeId())) {
                return Collections.singletonList(r);
            }
        }
        return forest;
    }
    
    /**
     * Build a single-root tree WITHOUT mutating the input.
     *
     * @param flat              flat nodes (original list is not mutated)
     * @param rootId            expected root id (nullable)
     * @param siblingComparator comparator for siblings (null = keep input order)
     * @param <I>               id type
     * @param <T>               node type (must be Serializable)
     * @return [root] if found; else forest
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toTreeCloned(
            List<T> flat,
            I rootId,
            Comparator<T> siblingComparator) {
        if (flat == null || flat.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> clones = cloneAndReset(flat);
        return toTree(clones, rootId, siblingComparator);
    }
    
    /**
     * Build a single-root tree WITHOUT mutating the input.
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toTreeCloned(
            List<T> flat,
            I rootId) {
        return toTreeCloned(flat, rootId, null);
    }
    
    /**
     * Build a subtree starting from the given nodeId.
     * <p>
     * - Returns a singleton list [startNode] if found; otherwise returns empty list.<br>
     * - Levels are re-based so that the start node has level = 0.<br>
     * - Siblings keep input order when {@code siblingComparator} is null.
     *
     * @param flat              flat list (may contain multiple unrelated trees)
     * @param startId           the node id to start from
     * @param siblingComparator comparator for siblings (null = keep input order)
     * @return singleton list containing the subtree root, or empty list if not found
     */
    public static <I, T extends TreeData<I>> List<T> toSubTree(List<T> flat,
                                                               I startId,
                                                               Comparator<T> siblingComparator) {
        if (flat == null || flat.isEmpty() || startId == null) {
            return Collections.emptyList();
        }
        
        Map<I, T> byId = indexById(flat);
        T start = byId.get(startId);
        if (start == null) {
            return Collections.emptyList();
        }
        
        Map<I, List<T>> childrenByParent = groupChildrenByParent(byId);
        
        attachChildren(byId, childrenByParent, siblingComparator);
        assignLevels(Collections.singletonList(start));
        
        return Collections.singletonList(start);
    }
    
    /**
     * Overload that keeps insertion order for siblings (no comparator).
     */
    public static <I, T extends TreeData<I>> List<T> toSubTree(List<T> flat, I startId) {
        return toSubTree(flat, startId, null);
    }
    
    /**
     * Build a subtree WITHOUT mutating the input.
     *
     * @param flat              original flat nodes (will NOT be mutated)
     * @param startId           the node id to start from (nullable → empty result)
     * @param siblingComparator comparator for siblings (null = keep input order)
     * @param <I>               id type
     * @param <T>               node type (must be Serializable)
     * @return singleton list [startNodeSubtree] if found; otherwise empty list
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toSubTreeCloned(
            List<T> flat,
            I startId,
            Comparator<T> siblingComparator) {
        if (flat == null || flat.isEmpty() || startId == null) {
            return Collections.emptyList();
        }
        
        List<T> clones = cloneAndReset(flat);
        return toSubTree(clones, startId, siblingComparator);
    }
    
    /**
     * Build a subtree WITHOUT mutating the input.
     */
    public static <I, T extends TreeData<I> & Serializable> List<T> toSubTreeCloned(List<T> flat, I startId) {
        return toSubTreeCloned(flat, startId, null);
    }
    
    // region Helpers
    
    /**
     * Deep-clone all nodes and clear tree-related state.
     */
    private static <I, T extends TreeData<I> & Serializable> List<T> cloneAndReset(List<T> src) {
        List<T> out = new ArrayList<>(src.size());
        for (T n : src) {
            if (n == null) {
                continue;
            }
            T c = ObjectUtils.clone(n); // Deep clone via SerializationUtils
            c.setChildren(null);
            c.setLevel(0);
            out.add(c);
        }
        return out;
    }
    
    /**
     * Index by ID (LinkedHashMap preserves input order).
     */
    private static <I, T extends TreeData<I>> Map<I, T> indexById(List<T> flat) {
        Map<I, T> byId = new LinkedHashMap<>();
        for (T n : flat) {
            if (n != null) {
                byId.put(n.getNodeId(), n);
            }
        }
        return byId;
    }
    
    /**
     * Group children lists by parentId (skip null to keep map small).
     */
    private static <I, T extends TreeData<I>> Map<I, List<T>> groupChildrenByParent(Map<I, T> byId) {
        Map<I, List<T>> childrenByParent = new HashMap<>();
        for (T n : byId.values()) {
            I pid = n.getParentNodeId();
            if (pid != null) {
                childrenByParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(n);
            }
        }
        return childrenByParent;
    }
    
    /**
     * Roots = nodes whose parentId is null or missing from byId.
     */
    private static <I, T extends TreeData<I>> List<T> findRoots(Map<I, T> byId) {
        List<T> roots = new ArrayList<>();
        for (T n : byId.values()) {
            I pid = n.getParentNodeId();
            if (pid == null || !byId.containsKey(pid)) {
                roots.add(n);
            }
        }
        return roots;
    }
    
    /**
     * Attach children to parents (optionally sorted).
     */
    private static <I, T extends TreeData<I>> void attachChildren(Map<I, T> byId,
                                                                  Map<I, List<T>> childrenByParent,
                                                                  Comparator<T> siblingComparator) {
        for (T n : byId.values()) {
            List<T> kids = childrenByParent.get(n.getNodeId());
            if (kids == null || kids.isEmpty()) {
                n.setChildren(Collections.emptyList());
                continue;
            }
            if (siblingComparator != null && kids.size() > 1) {
                List<T> copy = new ArrayList<>(kids);
                copy.sort(siblingComparator);
                n.setChildren(copy);
            } else {
                n.setChildren(kids);
            }
        }
    }
    
    /**
     * BFS level assignment with cycle protection.
     */
    private static <I, T extends TreeData<I>> void assignLevels(List<T> roots) {
        if (roots == null || roots.isEmpty()) {
            return;
        }
        
        Set<Object> visited = new HashSet<>();
        Deque<T> q = new ArrayDeque<>();
        
        seedRoots(roots, q, visited);
        
        while (!q.isEmpty()) {
            T cur = q.pollFirst();
            int next = safeLevel(cur) + 1;
            
            List<T> kids = cur.getChildrenTyped();
            if (kids == null || kids.isEmpty()) {
                continue;
            }
            for (T child : kids) {
                tryEnqueue(child, next, q, visited);
            }
        }
    }
    
    /**
     * Seed all roots into the queue and mark visited IDs.
     */
    private static <T extends TreeData<?>> void seedRoots(List<T> roots, Deque<T> q, Set<Object> visited) {
        for (T r : roots) {
            if (r == null) {
                continue;
            }
            r.setLevel(0);
            q.addLast(r);
            addIfNonNull(idOf(r), visited);
        }
    }
    
    /**
     * Enqueue a child if not null and not visited; set its level first.
     */
    private static <T extends TreeData<?>> void tryEnqueue(T child, int level, Deque<T> q, Set<Object> visited) {
        if (child == null) {
            return;
        }
        Object id = idOf(child);
        if (id != null && visited.contains(id)) {
            return; // break cycles
        }
        child.setLevel(level);
        q.addLast(child);
        addIfNonNull(id, visited);
    }
    
    private static Object idOf(TreeData<?> n) {
        return n.getNodeId();
    }
    
    private static void addIfNonNull(Object id, Set<Object> visited) {
        if (id != null) {
            visited.add(id);
        }
    }
    
    /**
     * Sort a list if comparator provided.
     */
    private static <T> void sortIfNeeded(List<T> list, Comparator<T> comparator) {
        if (comparator != null && list != null && list.size() > 1) {
            list.sort(comparator);
        }
    }
    
    private static int safeLevel(TreeData<?> n) {
        Integer lv = n.getLevel();
        return lv == null ? 0 : lv;
    }
    
    // endregion
}
