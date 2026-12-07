package com.valcub.shared.domain;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure hierarchy validator for tree-structured domains (menus, organizations).
 */
public final class DirectoryTree {

    public static final String ROOT = "0";

    private final Map<String, String> parents = new HashMap<>();

    public DirectoryTree(Map<String, String> parents) {
        this.parents.putAll(parents);
    }

    public static <T> DirectoryTree from(List<T> records, Function<T, String> idFn, Function<T, String> parentFn) {
        return new DirectoryTree(records.stream().collect(Collectors.toMap(idFn, parentFn)));
    }

    public Optional<Integer> depth(String id) {
        return depthIn(parents, id, new HashMap<>());
    }

    /**
     * Places or moves {@code id} under {@code parentId}, returning computed levels if valid
     * (no cycle, valid parent, within {@code maxDepth}), or empty when hierarchy is invalid.
     * Does not mutate this instance.
     */
    public Optional<Map<String, Integer>> place(String id, String parentId, int maxDepth) {
        if (id == null || ROOT.equals(id)) {
            return Optional.empty();
        }
        Map<String, String> nextParents = new HashMap<>(parents);
        nextParents.put(id, parentId);
        Map<String, Integer> levels = new HashMap<>(nextParents.size());
        for (String node : nextParents.keySet()) {
            Optional<Integer> level = depthIn(nextParents, node, levels);
            if (level.isEmpty() || level.get() > maxDepth) {
                return Optional.empty();
            }
        }
        return Optional.of(levels);
    }

    private static Optional<Integer> depthIn(
            Map<String, String> parentMap,
            String id,
            Map<String, Integer> memo
    ) {
        Integer cached = memo.get(id);
        if (cached != null) {
            return Optional.of(cached);
        }
        Set<String> visited = new HashSet<>();
        java.util.ArrayList<String> chain = new java.util.ArrayList<>();
        String node = id;
        int baseDepth = 0;
        while (!ROOT.equals(node)) {
            Integer known = memo.get(node);
            if (known != null) {
                baseDepth = known;
                break;
            }
            if (node == null || !visited.add(node) || !parentMap.containsKey(node)) {
                return Optional.empty();
            }
            chain.add(node);
            node = parentMap.get(node);
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            baseDepth++;
            memo.put(chain.get(i), baseDepth);
        }
        return Optional.of(baseDepth);
    }

    public static boolean matchesSiblings(List<String> siblings, List<String> ids) {
        return ids != null
                && ids.size() == siblings.size()
                && new HashSet<>(ids).equals(new HashSet<>(siblings));
    }
}
