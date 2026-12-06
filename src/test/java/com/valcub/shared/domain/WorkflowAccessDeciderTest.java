package com.valcub.shared.domain;

import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;
import com.valcub.shared.domain.WorkflowAccessDecider.RecordStatus;
import com.valcub.shared.port.UrlDataScopePort.PositionScope;
import com.valcub.shared.port.UrlDataScopePort.RoleScope;
import com.valcub.shared.port.UrlDataScopePort.UrlDataScope;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkflowAccessDeciderTest {

    @Test
    void guardsWriteOperationsByWorkflowStateAndInitiator() {
        assertTrue(WorkflowAccessDecider.canMutateRecord(false, RecordStatus.APPROVED, "u-other", "u-init"));

        assertTrue(WorkflowAccessDecider.canMutateRecord(true, RecordStatus.DRAFT, "u-init", "u-init"));
        assertTrue(WorkflowAccessDecider.canMutateRecord(true, RecordStatus.REJECTED, "u-init", "u-init"));
        assertFalse(WorkflowAccessDecider.canMutateRecord(true, RecordStatus.DRAFT, "u-other", "u-init"));
        assertFalse(WorkflowAccessDecider.canMutateRecord(true, RecordStatus.PENDING, "u-init", "u-init"));
        assertFalse(WorkflowAccessDecider.canMutateRecord(true, RecordStatus.APPROVED, "u-init", "u-init"));

        assertTrue(WorkflowAccessDecider.canSubmit(RecordStatus.DRAFT, "u-init", "u-init"));
        assertTrue(WorkflowAccessDecider.canSubmit(RecordStatus.REJECTED, "u-init", "u-init"));
        assertFalse(WorkflowAccessDecider.canSubmit(RecordStatus.PENDING, "u-init", "u-init"));
        assertFalse(WorkflowAccessDecider.canSubmit(RecordStatus.APPROVED, "u-init", "u-init"));
        assertFalse(WorkflowAccessDecider.canSubmit(RecordStatus.DRAFT, "u-other", "u-init"));

        assertTrue(WorkflowAccessDecider.canDisableWorkflow(0));
        assertFalse(WorkflowAccessDecider.canDisableWorkflow(1));
    }

    @Test
    void preventsMultiRoleOrgScopeBleedOnApprovalNodes() {
        UrlDataScope scope = new UrlDataScope(
                "u-approver",
                "org-sh",
                "m-101",
                "/data-pages/101",
                List.of(
                        new RoleScope("r-purchase", "PURCHASE", "采购角色", 1L, Set.of("org-sh")),
                        new RoleScope("r-finance", "FINANCE", "财务角色", 2L, Set.of("org-bj"))
                ),
                List.of(
                        new PositionScope("p-ops", "OPS", "运营岗位", Set.of("org-gz"))
                ),
                Set.of("org-sh", "org-bj", "org-gz")
        );

        NodeRule purchaseOnly = new NodeRule("n1", "采购审核", Set.of(), Set.of("r-purchase"), Set.of(), true);
        assertTrue(WorkflowAccessDecider.canActOnNode(scope, purchaseOnly, "org-sh"));
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, purchaseOnly, "org-bj"));
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, purchaseOnly, "org-gz"));

        NodeRule opsPositionOnly = new NodeRule("n2", "运营复核", Set.of(), Set.of(), Set.of("p-ops"), true);
        assertTrue(WorkflowAccessDecider.canActOnNode(scope, opsPositionOnly, "org-gz"));
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, opsPositionOnly, "org-sh"));

        NodeRule directUserScoped = new NodeRule("n3", "指定人审核", Set.of("u-approver"), Set.of(), Set.of(), true);
        assertTrue(WorkflowAccessDecider.canActOnNode(scope, directUserScoped, "org-bj"));
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, directUserScoped, "org-sz"));

        NodeRule unscopedRole = new NodeRule("n4", "不限机构审核", Set.of(), Set.of("r-purchase"), Set.of(), false);
        assertTrue(WorkflowAccessDecider.canActOnNode(scope, unscopedRole, "org-sz"));

        NodeRule mixedCategories = new NodeRule("n5", "混选非法", Set.of("u-approver"), Set.of("r-purchase"), Set.of(), true);
        assertFalse(mixedCategories.hasSingleApproverCategory());
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, mixedCategories, "org-sh"));

        NodeRule allCategories = new NodeRule("n6", "全选非法", Set.of("u-approver"), Set.of("r-purchase"), Set.of("p-ops"), true);
        assertFalse(allCategories.hasSingleApproverCategory());
        assertFalse(WorkflowAccessDecider.canActOnNode(scope, allCategories, "org-sh"));
    }
}
