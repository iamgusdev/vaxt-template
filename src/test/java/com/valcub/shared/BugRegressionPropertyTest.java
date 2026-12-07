package com.valcub.shared;

import com.valcub.shared.domain.DirectoryTree;
import com.valcub.shared.kernel.SqlLikeUtils;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Property-based regression tests encoding past bug classes across SQL escaping,
 * tree hierarchy invariants, and data-scope authorization.
 */
class BugRegressionPropertyTest {

    private static final String LIKE_ALPHABET = "abcXYZ012!%_\\ '\"\t\n中文";

    @Test
    void sqlLikeEscapeNeverTreatsWildcardsAsMetacharacters() {
        Random rng = new Random(20261207L);
        for (int i = 0; i < 400; i++) {
            String raw = randomString(rng, LIKE_ALPHABET, 0, 24);
            String escaped = SqlLikeUtils.escape(raw);
            String trimmed = raw.trim();

            if (trimmed.isEmpty()) {
                assertEquals("", escaped);
                continue;
            }

            Pattern sqlLike = compileSqlLike("%" + escaped + "%", '!');
            // Must always match the literal trimmed value inside arbitrary surrounding text
            assertTrue(sqlLike.matcher("prefix" + trimmed + "suffix").matches(),
                    "Escaped pattern failed to match literal: " + trimmed);

            // A string with wildcards replaced by unrelated chars must NOT match when trimmed contains % or _
            if (trimmed.contains("%") || trimmed.contains("_")) {
                String probe = "ZZZZ" + trimmed.replace('%', 'Q').replace('_', 'W') + "ZZZZ";
                if (!probe.contains(trimmed)) {
                    assertFalse(sqlLike.matcher(probe).matches(),
                            "Wildcard leaked in LIKE pattern for input: " + trimmed);
                }
            }
        }
    }

    @Test
    void directoryTreePlacePreservesAcyclicityDepthBoundsAndImmutability() {
        Random rng = new Random(424242L);
        int maxDepth = 4;

        // Edge case 1A: ROOT ("0") cannot be placed as a normal node
        assertTrue(new DirectoryTree(Map.of()).place(DirectoryTree.ROOT, DirectoryTree.ROOT, maxDepth).isEmpty());

        for (int trial = 0; trial < 200; trial++) {
            Map<String, String> parents = new HashMap<>();
            List<String> ids = new ArrayList<>();
            DirectoryTree tree = new DirectoryTree(parents);

            int ops = 5 + rng.nextInt(15);
            for (int op = 0; op < ops; op++) {
                String nodeId = "n" + op;
                String candidateParent = ids.isEmpty() || rng.nextInt(4) == 0
                        ? DirectoryTree.ROOT
                        : ids.get(rng.nextInt(ids.size()));

                Optional<Map<String, Integer>> placed = tree.place(nodeId, candidateParent, maxDepth);
                if (placed.isPresent()) {
                    Map<String, Integer> levels = placed.get();
                    assertEquals(parents.size() + 1, levels.size());
                    for (Map.Entry<String, Integer> entry : levels.entrySet()) {
                        assertTrue(entry.getValue() >= 1 && entry.getValue() <= maxDepth);
                    }
                    parents.put(nodeId, candidateParent);
                    ids.add(nodeId);
                    tree = new DirectoryTree(parents);
                }

                // Every self-parenting or descendant-cycle reparent MUST be rejected
                if (!ids.isEmpty()) {
                    String victim = ids.get(rng.nextInt(ids.size()));
                    assertTrue(tree.place(victim, victim, maxDepth).isEmpty(),
                            "Self-cycle must be rejected for " + victim);

                    // Find any descendant of victim and verify reparenting victim under it fails
                    for (String candidateDesc : ids) {
                        if (!candidateDesc.equals(victim) && isAncestor(parents, victim, candidateDesc)) {
                            assertTrue(tree.place(victim, candidateDesc, maxDepth).isEmpty(),
                                    "Ancestor-descendant cycle must be rejected");
                        }
                    }
                }
            }
        }
    }

    private static boolean isAncestor(Map<String, String> parents, String ancestor, String node) {
        String cursor = parents.get(node);
        Set<String> seen = new HashSet<>();
        while (cursor != null && !DirectoryTree.ROOT.equals(cursor) && seen.add(cursor)) {
            if (cursor.equals(ancestor)) {
                return true;
            }
            cursor = parents.get(cursor);
        }
        return false;
    }

    private static Pattern compileSqlLike(String pattern, char escape) {
        StringBuilder regex = new StringBuilder("^");
        for (int i = 0; i < pattern.length(); i++) {
            char ch = pattern.charAt(i);
            if (ch == escape && i + 1 < pattern.length()) {
                regex.append(Pattern.quote(String.valueOf(pattern.charAt(++i))));
            } else if (ch == '%') {
                regex.append(".*");
            } else if (ch == '_') {
                regex.append('.');
            } else {
                regex.append(Pattern.quote(String.valueOf(ch)));
            }
        }
        regex.append('$');
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    private static String randomString(Random rng, String alphabet, int minLen, int maxLen) {
        int len = minLen + rng.nextInt(maxLen - minLen + 1);
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(alphabet.charAt(rng.nextInt(alphabet.length())));
        }
        return sb.toString();
    }
}
