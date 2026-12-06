package com.valcub.shared.port;

import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Anti-corruption port isolating business modules from the underlying Warm-Flow workflow engine.
 */
public interface WorkflowPort {

    record PublishedDefinition(
            long definitionId,
            String flowCode,
            String version
    ) {
    }

    record InstanceSnapshot(
            long instanceId,
            long definitionId,
            String flowCode,
            String businessId,
            String currentNodeCode,
            String currentNodeName,
            boolean completed,
            boolean rejected
    ) {
    }

    record TaskView(
            long taskId,
            long instanceId,
            long definitionId,
            String businessId,
            String nodeCode,
            String nodeName,
            Set<String> permissionFlags
    ) {
        public TaskView {
            permissionFlags = permissionFlags == null ? Set.of() : Set.copyOf(permissionFlags);
        }
    }

    record HistoryEntry(
            long historyId,
            long instanceId,
            String nodeCode,
            String nodeName,
            String approver,
            String action,
            String message,
            Instant createdAt
    ) {
    }

    /**
     * Publishes a linear sequence of approval nodes as a new versioned Warm-Flow definition.
     * In-flight instances stay bound to their original {@code definitionId}.
     */
    PublishedDefinition publishLinearDefinition(String flowCode, String flowName, List<NodeRule> nodes);

    /**
     * Starts a new workflow instance for the given {@code businessId} on the latest published
     * version of {@code flowCode}.
     */
    InstanceSnapshot start(String flowCode, String businessId, String initiatorUserId);

    /**
     * Approves the active task and advances the instance to the next node or completion.
     */
    InstanceSnapshot approve(long taskId, String approverUserId, Set<String> permissionFlags, String comment);

    /**
     * Rejects the active task back to start (marking the record rejected for initiator rework).
     */
    InstanceSnapshot reject(long taskId, String approverUserId, Set<String> permissionFlags, String comment);

    /**
     * Lists active tasks for the given {@code flowCode} whose persisted permission flags overlap
     * with {@code permissionFlags}. Callers must still re-verify live {@code UrlDataScope}.
     */
    List<TaskView> listActiveTasks(String flowCode, Set<String> permissionFlags);

    /**
     * O(1) lookup of a single active task by ID, verifying it belongs to {@code flowCode} and
     * matches at least one flag in {@code permissionFlags}.
     */
    Optional<TaskView> findActiveTask(String flowCode, long taskId, Set<String> permissionFlags);

    /**
     * Lists approval history entries for a workflow instance.
     */
    List<HistoryEntry> listHistory(long instanceId);

    /**
     * Counts non-completed instances across all versions of {@code flowCode}.
     */
    long countActiveInstances(String flowCode);

    /**
     * Encodes user, role, and position IDs into Warm-Flow permission flag strings.
     */
    static Set<String> toPermissionFlags(String userId, Set<String> roleIds, Set<String> positionIds) {
        var flags = new java.util.LinkedHashSet<String>();
        if (userId != null && !userId.isBlank()) {
            flags.add("user:" + userId);
        }
        if (roleIds != null) {
            for (String roleId : roleIds) {
                if (roleId != null && !roleId.isBlank()) {
                    flags.add("role:" + roleId);
                }
            }
        }
        if (positionIds != null) {
            for (String positionId : positionIds) {
                if (positionId != null && !positionId.isBlank()) {
                    flags.add("position:" + positionId);
                }
            }
        }
        return Set.copyOf(flags);
    }
}
