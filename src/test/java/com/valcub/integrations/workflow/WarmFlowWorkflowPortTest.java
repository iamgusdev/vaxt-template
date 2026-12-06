package com.valcub.integrations.workflow;

import com.valcub.shared.domain.WorkflowAccessDecider;
import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;
import com.valcub.shared.port.WorkflowPort;
import com.valcub.shared.port.WorkflowPort.HistoryEntry;
import com.valcub.shared.port.WorkflowPort.InstanceSnapshot;
import com.valcub.shared.port.WorkflowPort.PublishedDefinition;
import com.valcub.shared.port.WorkflowPort.TaskView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class WarmFlowWorkflowPortTest {

    @Autowired
    WorkflowPort workflowPort;

    @Test
    void publishesLinearWorkflowPreservesInFlightVersionAndCompletesApproval() {
        String flowCode = "dp_purchase_flow";
        PublishedDefinition v1 = workflowPort.publishLinearDefinition(flowCode, "采购审批", List.of(
                new NodeRule("node_purchase", "采购审核", Set.of(), Set.of("r-purchase"), Set.of(), true),
                new NodeRule("node_ops", "运营复核", Set.of(), Set.of(), Set.of("p-ops"), true)
        ));
        assertTrue(v1.definitionId() > 0);
        assertEquals(0L, workflowPort.countActiveInstances(flowCode));

        // Start instance on v1
        InstanceSnapshot started = workflowPort.start(flowCode, "biz-1001", "u-initiator");
        assertEquals(v1.definitionId(), started.definitionId());
        assertEquals("node_purchase", started.currentNodeCode());
        assertFalse(started.completed());
        assertEquals(1L, workflowPort.countActiveInstances(flowCode));
        assertFalse(WorkflowAccessDecider.canDisableWorkflow(workflowPort.countActiveInstances(flowCode)));

        // Republish v2 with different single node; in-flight biz-1001 must remain bound to v1
        PublishedDefinition v2 = workflowPort.publishLinearDefinition(flowCode, "采购审批v2", List.of(
                new NodeRule("node_direct", "直审", Set.of("u-boss"), Set.of(), Set.of(), false)
        ));
        assertNotEquals(v1.definitionId(), v2.definitionId());

        Set<String> purchaseFlags = WorkflowPort.toPermissionFlags("u-buyer", Set.of("r-purchase"), Set.of());
        List<TaskView> purchaseTasks = workflowPort.listActiveTasks(flowCode, purchaseFlags);
        assertEquals(1, purchaseTasks.size());
        assertEquals("biz-1001", purchaseTasks.getFirst().businessId());
        assertEquals(v1.definitionId(), purchaseTasks.getFirst().definitionId());

        // Approve node 1 -> advances to node 2 of v1 (node_ops)
        InstanceSnapshot afterNode1 = workflowPort.approve(
                purchaseTasks.getFirst().taskId(), "u-buyer", purchaseFlags, "采购通过");
        assertEquals("node_ops", afterNode1.currentNodeCode());
        assertFalse(afterNode1.completed());

        Set<String> opsFlags = WorkflowPort.toPermissionFlags("u-ops", Set.of(), Set.of("p-ops"));
        List<TaskView> opsTasks = workflowPort.listActiveTasks(flowCode, opsFlags);
        assertEquals(1, opsTasks.size());
        assertEquals("node_ops", opsTasks.getFirst().nodeCode());

        // Approve node 2 -> completes
        InstanceSnapshot completed = workflowPort.approve(
                opsTasks.getFirst().taskId(), "u-ops", opsFlags, "运营通过");
        assertTrue(completed.completed());
        assertEquals(0L, workflowPort.countActiveInstances(flowCode));
        assertTrue(WorkflowAccessDecider.canDisableWorkflow(workflowPort.countActiveInstances(flowCode)));

        List<HistoryEntry> history = workflowPort.listHistory(started.instanceId());
        assertTrue(history.size() >= 2);

        // New instance uses v2 and supports reject
        InstanceSnapshot v2Instance = workflowPort.start(flowCode, "biz-1002", "u-initiator");
        assertEquals(v2.definitionId(), v2Instance.definitionId());
        assertEquals("node_direct", v2Instance.currentNodeCode());

        Set<String> bossFlags = WorkflowPort.toPermissionFlags("u-boss", Set.of(), Set.of());
        List<TaskView> bossTasks = workflowPort.listActiveTasks(flowCode, bossFlags);
        assertEquals(1, bossTasks.size());
        InstanceSnapshot rejected = workflowPort.reject(
                bossTasks.getFirst().taskId(), "u-boss", bossFlags, "退回修改");
        assertTrue(rejected.rejected());
    }
}
