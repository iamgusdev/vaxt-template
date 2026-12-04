package com.valcub.modules.organization.domain.rule;

import com.valcub.modules.organization.domain.error.OrganizationError;
import com.valcub.modules.organization.domain.event.OrganizationEvent;
import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.shared.domain.DirectoryTree;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pure functional decider governing organization creation, updates (with cascaded level updates), and deletion.
 * Zero Spring, IO, or persistence dependencies.
 */
public final class OrganizationDecider {

    public record OrganizationDraft(String parentId, String name, boolean enabled) {
    }

    public record LevelUpdate(String id, int level) {
    }

    public record OrganizationMutation(OrganizationNode node, List<LevelUpdate> cascadedLevelUpdates) {
        public OrganizationMutation {
            cascadedLevelUpdates = List.copyOf(cascadedLevelUpdates);
        }
    }

    private OrganizationDecider() {
    }

    public static Result<CommandOutcome<OrganizationMutation, OrganizationEvent>, OrganizationError> create(
            String newId,
            List<OrganizationNode> existing,
            OrganizationDraft draft,
            long nextVersion,
            Instant now
    ) {
        Optional<Map<String, Integer>> levelsOpt = DirectoryTree
                .from(existing, OrganizationNode::id, OrganizationNode::parentId)
                .place(newId, draft.parentId(), Integer.MAX_VALUE);
        if (levelsOpt.isEmpty()) {
            return Result.err(OrganizationError.INVALID_HIERARCHY);
        }

        Map<String, Integer> levels = levelsOpt.get();
        int level = levels.get(newId);
        OrganizationNode node = new OrganizationNode(
                newId,
                draft.parentId(),
                draft.name().trim(),
                level,
                draft.enabled(),
                nextVersion
        );
        List<LevelUpdate> cascades = computeCascades(existing, newId, levels);
        return Result.ok(CommandOutcome.of(
                new OrganizationMutation(node, cascades),
                new OrganizationEvent.OrganizationCreated(newId, draft.parentId(), level, now)
        ));
    }

    public static Result<CommandOutcome<OrganizationMutation, OrganizationEvent>, OrganizationError> update(
            String id,
            List<OrganizationNode> existing,
            OrganizationDraft draft,
            long nextVersion,
            Instant now
    ) {
        boolean exists = existing.stream().anyMatch(org -> org.id().equals(id));
        if (!exists) {
            return Result.err(OrganizationError.NOT_FOUND);
        }

        Optional<Map<String, Integer>> levelsOpt = DirectoryTree
                .from(existing, OrganizationNode::id, OrganizationNode::parentId)
                .place(id, draft.parentId(), Integer.MAX_VALUE);
        if (levelsOpt.isEmpty()) {
            return Result.err(OrganizationError.INVALID_HIERARCHY);
        }

        Map<String, Integer> levels = levelsOpt.get();
        int level = levels.get(id);
        OrganizationNode node = new OrganizationNode(
                id,
                draft.parentId(),
                draft.name().trim(),
                level,
                draft.enabled(),
                nextVersion
        );
        List<LevelUpdate> cascades = computeCascades(existing, id, levels);
        return Result.ok(CommandOutcome.of(
                new OrganizationMutation(node, cascades),
                new OrganizationEvent.OrganizationUpdated(id, draft.parentId(), level, now)
        ));
    }

    public static Result<OrganizationEvent.OrganizationDeleted, OrganizationError> delete(
            String id,
            List<OrganizationNode> existing,
            boolean referenced,
            Instant now
    ) {
        boolean exists = existing.stream().anyMatch(org -> org.id().equals(id));
        if (!exists) {
            return Result.err(OrganizationError.NOT_FOUND);
        }
        if (referenced) {
            return Result.err(OrganizationError.REFERENCED);
        }
        boolean hasChildren = existing.stream().anyMatch(org -> id.equals(org.parentId()));
        if (hasChildren) {
            return Result.err(OrganizationError.HAS_CHILDREN);
        }
        return Result.ok(new OrganizationEvent.OrganizationDeleted(id, now));
    }

    private static List<LevelUpdate> computeCascades(
            List<OrganizationNode> existing,
            String targetId,
            Map<String, Integer> levels
    ) {
        return existing.stream()
                .filter(org -> !org.id().equals(targetId) && org.level() != levels.get(org.id()))
                .map(org -> new LevelUpdate(org.id(), levels.get(org.id())))
                .toList();
    }
}
