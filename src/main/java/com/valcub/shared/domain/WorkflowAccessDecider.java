package com.valcub.shared.domain;

import com.valcub.shared.port.UrlDataScopePort.PositionScope;
import com.valcub.shared.port.UrlDataScopePort.RoleScope;
import com.valcub.shared.port.UrlDataScopePort.UrlDataScope;

import java.util.Set;

/**
 * Pure domain evaluator for workflow write-state guards, disable guards, and live per-node
 * approver + organization-scope authorization.
 */
public final class WorkflowAccessDecider {

    public enum RecordStatus {
        DRAFT,
        PENDING,
        APPROVED,
        REJECTED
    }

    public record NodeRule(
            String nodeCode,
            String nodeName,
            Set<String> userIds,
            Set<String> roleIds,
            Set<String> positionIds,
            boolean orgScopeEnabled
    ) {
        public NodeRule {
            userIds = sanitizeSet(userIds);
            roleIds = sanitizeSet(roleIds);
            positionIds = sanitizeSet(positionIds);
        }

        private static Set<String> sanitizeSet(Set<String> raw) {
            if (raw == null || raw.isEmpty()) {
                return Set.of();
            }
            java.util.LinkedHashSet<String> clean = new java.util.LinkedHashSet<>();
            for (String item : raw) {
                if (item != null && !item.isBlank()) {
                    clean.add(item);
                }
            }
            return Set.copyOf(clean);
        }

        public boolean hasAnyApprover() {
            return !userIds.isEmpty() || !roleIds.isEmpty() || !positionIds.isEmpty();
        }

        /**
         * A workflow node must bind strictly one approver category: user, role, or position
         * (never empty and never mixing multiple categories).
         */
        public boolean hasSingleApproverCategory() {
            int categories = (userIds.isEmpty() ? 0 : 1)
                    + (roleIds.isEmpty() ? 0 : 1)
                    + (positionIds.isEmpty() ? 0 : 1);
            return categories == 1;
        }
    }

    private WorkflowAccessDecider() {
    }

    /**
     * When workflow is enabled, only the initiator may update or delete a record, and only while
     * it is in {@link RecordStatus#DRAFT} or {@link RecordStatus#REJECTED}.
     */
    public static boolean canMutateRecord(
            boolean workflowEnabled,
            RecordStatus status,
            String actorUserId,
            String recordCreatorId
    ) {
        if (!workflowEnabled) {
            return true;
        }
        return isEditableStatus(status) && isSameActor(actorUserId, recordCreatorId);
    }

    /**
     * Only the initiator may submit a record for approval while in {@code DRAFT} or {@code REJECTED}.
     */
    public static boolean canSubmit(
            RecordStatus status,
            String actorUserId,
            String recordCreatorId
    ) {
        return isEditableStatus(status) && isSameActor(actorUserId, recordCreatorId);
    }

    /**
     * Disabling workflow on a published page is allowed only when no active instances remain.
     */
    public static boolean canDisableWorkflow(long activeInstanceCount) {
        return activeInstanceCount <= 0L;
    }

    /**
     * Evaluates whether the live {@link UrlDataScope} authorizes the caller to view, approve, or
     * reject a task at {@code nodeRule} for a record owned by {@code recordOrgId}.
     *
     * <p>Role and position matches strictly use the per-source {@code orgIds} of the matched role
     * or position (never {@code mergedOrgIds}), preventing multi-role organization scope bleed.
     * Direct-user matches intersect with {@code mergedOrgIds} when {@code orgScopeEnabled} is true.
     */
    public static boolean canActOnNode(UrlDataScope scope, NodeRule nodeRule, String recordOrgId) {
        if (scope == null || nodeRule == null || !nodeRule.hasSingleApproverCategory()) {
            return false;
        }
        boolean hasRecordOrg = recordOrgId != null && !recordOrgId.isBlank();

        if (nodeRule.userIds().contains(scope.userId())) {
            if (!nodeRule.orgScopeEnabled() || (hasRecordOrg && scope.mergedOrgIds().contains(recordOrgId))) {
                return true;
            }
        }

        if (!nodeRule.roleIds().isEmpty()) {
            for (RoleScope role : scope.roles()) {
                if (nodeRule.roleIds().contains(role.roleId())
                        && (!nodeRule.orgScopeEnabled() || (hasRecordOrg && role.orgIds().contains(recordOrgId)))) {
                    return true;
                }
            }
        }

        if (!nodeRule.positionIds().isEmpty()) {
            for (PositionScope position : scope.positions()) {
                if (nodeRule.positionIds().contains(position.positionId())
                        && (!nodeRule.orgScopeEnabled() || (hasRecordOrg && position.orgIds().contains(recordOrgId)))) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean isEditableStatus(RecordStatus status) {
        return status == RecordStatus.DRAFT || status == RecordStatus.REJECTED;
    }

    private static boolean isSameActor(String actorUserId, String recordCreatorId) {
        return actorUserId != null && !actorUserId.isBlank() && actorUserId.equals(recordCreatorId);
    }
}
