package com.valcub.shared.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SharedTreeTest {

    record Item(String id, String parentId) {
    }

    @Test
    void directoryTreePlaceDoesNotMutateInstanceOnFailure() {
        DirectoryTree tree = new DirectoryTree(Map.of(
                "root", DirectoryTree.ROOT,
                "child", "root"
        ));

        // Attempt an invalid cycle (root -> child)
        Optional<Map<String, Integer>> invalid = tree.place("root", "child", 10);
        assertTrue(invalid.isEmpty());

        // Instance must remain uncorrupted and accept a valid placement afterwards
        Optional<Map<String, Integer>> valid = tree.place("leaf", "child", 10);
        assertTrue(valid.isPresent());
        assertEquals(1, valid.get().get("root"));
        assertEquals(2, valid.get().get("child"));
        assertEquals(3, valid.get().get("leaf"));
        assertEquals(Optional.of(1), tree.depth("root"));
        assertEquals(Optional.of(2), tree.depth("child"));
    }

    @Test
    void directoryTreeEnforcesMaxDepth() {
        DirectoryTree tree = new DirectoryTree(Map.of(
                "a", DirectoryTree.ROOT,
                "b", "a"
        ));
        assertTrue(tree.place("c", "b", 2).isEmpty());
        assertTrue(tree.place("c", "b", 3).isPresent());
    }

    @Test
    void treeNodeBuildDoesNotStackOverflowOnCyclicInput() {
        List<Item> cyclic = List.of(
                new Item("root", DirectoryTree.ROOT),
                new Item("a", "root"),
                new Item("b", "a"),
                new Item("a-loop", "b")
        );
        // Self-cycle under root
        List<Item> selfCycle = List.of(
                new Item("root", DirectoryTree.ROOT),
                new Item("self", "self")
        );
        List<TreeNode<Item>> normalTree = TreeNode.build(cyclic, Item::id, Item::parentId);
        assertEquals(1, normalTree.size());
        assertEquals("root", normalTree.get(0).item().id());

        List<TreeNode<Item>> safeTree = TreeNode.build(selfCycle, Item::id, Item::parentId);
        assertEquals(1, safeTree.size());
        assertEquals("root", safeTree.get(0).item().id());
    }
}
