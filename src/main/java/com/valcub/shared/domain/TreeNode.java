package com.valcub.shared.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
            if ("0".equals(parentId) || !byId.containsKey(parentId)) {
                roots.add(item);
            }
        }
        return roots.stream().map(root -> toNode(root, idFn, byParent)).toList();
    }

    private static <T> TreeNode<T> toNode(
            T item,
            Function<T, String> idFn,
            Map<String, List<T>> byParent
    ) {
        List<T> childItems = byParent.getOrDefault(idFn.apply(item), List.of());
        List<TreeNode<T>> children = childItems.stream()
                .map(child -> toNode(child, idFn, byParent))
                .toList();
        return new TreeNode<>(item, children);
    }
}
