package com.valcub.shared.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure tree node structure shared across hierarchical modules.
 */
public record TreeNode<T>(T item, List<TreeNode<T>> children) {

    public TreeNode {
        children = children == null ? List.of() : List.copyOf(children);
    }

    public static <T> List<TreeNode<T>> build(
            List<T> items,
            Function<T, String> idFn,
            Function<T, String> parentIdFn
    ) {
        Map<String, List<T>> byParent = new LinkedHashMap<>();
        Map<String, T> byId = new LinkedHashMap<>();
        for (T item : items) {
            byId.put(idFn.apply(item), item);
            byParent.computeIfAbsent(parentIdFn.apply(item), k -> new ArrayList<>()).add(item);
        }
        List<T> roots = new ArrayList<>();
        for (T item : items) {
            String parentId = parentIdFn.apply(item);
            if (DirectoryTree.ROOT.equals(parentId) || !byId.containsKey(parentId)) {
                roots.add(item);
            }
        }
        return roots.stream().map(root -> toNode(root, idFn, byParent, new HashSet<>())).toList();
    }

    private static <T> TreeNode<T> toNode(
            T item,
            Function<T, String> idFn,
            Map<String, List<T>> byParent,
            Set<String> path
    ) {
        String id = idFn.apply(item);
        if (!path.add(id)) {
            return new TreeNode<>(item, List.of());
        }
        List<T> childItems = byParent.getOrDefault(id, List.of());
        List<TreeNode<T>> children = childItems.stream()
                .filter(child -> !path.contains(idFn.apply(child)))
                .map(child -> toNode(child, idFn, byParent, path))
                .toList();
        path.remove(id);
        return new TreeNode<>(item, children);
    }
}
