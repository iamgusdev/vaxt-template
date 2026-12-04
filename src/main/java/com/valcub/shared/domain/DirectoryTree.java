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
        Set<String> visited = new HashSet<>();
        String node = id;
        while (!ROOT.equals(node)) {
            if (node == null || !visited.add(node)) {
                return Optional.empty();
            }
            node = parents.get(node);
        }
        return Optional.of(visited.size());
    }

    /**
     * Places or moves {@code id} under {@code parentId}, returning computed levels if valid
     * (no cycle, valid parent, within {@code maxDepth}), or empty when hierarchy is invalid.
     */
    public Optional<Map<String, Integer>> place(String id, String parentId, int maxDepth) {
        parents.put(id, parentId);
        Map<String, Integer> levels = new HashMap<>();
        for (String node : parents.keySet()) {
            Optional<Integer> level = depth(node);
            if (level.isEmpty() || level.get() > maxDepth) {
                return Optional.empty();
            }
            levels.put(node, level.get());
        }
        return Optional.of(levels);
    }

    public static boolean matchesSiblings(List<String> siblings, List<String> ids) {
        return ids != null
                && ids.size() == siblings.size()
                && new HashSet<>(ids).equals(new HashSet<>(siblings));
    }
}
