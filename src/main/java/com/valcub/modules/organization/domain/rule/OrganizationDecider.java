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

    private static final int MAX_DEPTH = 32;

    public record OrganizationDraft(String parentId, String name, Boolean enabled) {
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
        if (draft == null || draft.name() == null || draft.name().isBlank()) {
            return Result.err(OrganizationError.INVALID_NAME);
        }

        Optional<Map<String, Integer>> levelsOpt = DirectoryTree
                .from(existing, OrganizationNode::id, OrganizationNode::parentId)
                .place(newId, draft.parentId(), MAX_DEPTH);
        if (levelsOpt.isEmpty()) {
            return Result.err(OrganizationError.INVALID_HIERARCHY);
        }

        Map<String, Integer> levels = levelsOpt.get();
        int level = levels.get(newId);
        boolean enabled = draft.enabled() == null || draft.enabled();
        OrganizationNode node = new OrganizationNode(
                newId,
                draft.parentId(),
                draft.name().trim(),
                level,
                enabled,
                nextVersion
        );
        return Result.ok(CommandOutcome.of(
                new OrganizationMutation(node, List.of()),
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
        Optional<OrganizationNode> oldOpt = existing.stream().filter(org -> org.id().equals(id)).findFirst();
        if (oldOpt.isEmpty()) {
            return Result.err(OrganizationError.NOT_FOUND);
        }
        if (draft == null || draft.name() == null || draft.name().isBlank()) {
            return Result.err(OrganizationError.INVALID_NAME);
        }

        Optional<Map<String, Integer>> levelsOpt = DirectoryTree
                .from(existing, OrganizationNode::id, OrganizationNode::parentId)
                .place(id, draft.parentId(), MAX_DEPTH);
        if (levelsOpt.isEmpty()) {
            return Result.err(OrganizationError.INVALID_HIERARCHY);
        }

        Map<String, Integer> levels = levelsOpt.get();
        int level = levels.get(id);
        boolean enabled = draft.enabled() != null ? draft.enabled() : oldOpt.get().enabled();
        OrganizationNode node = new OrganizationNode(
                id,
                draft.parentId(),
                draft.name().trim(),
                level,
                enabled,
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
