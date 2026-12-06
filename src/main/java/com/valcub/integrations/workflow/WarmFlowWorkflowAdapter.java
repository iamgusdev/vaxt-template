package com.valcub.integrations.workflow;

import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;
import com.valcub.shared.port.WorkflowPort;
import org.dromara.warm.flow.core.dto.DefJson;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.dto.NodeJson;
import org.dromara.warm.flow.core.dto.SkipJson;
import org.dromara.warm.flow.core.entity.Definition;
import org.dromara.warm.flow.core.entity.HisTask;
import org.dromara.warm.flow.core.entity.Instance;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.entity.User;
import org.dromara.warm.flow.core.enums.FlowStatus;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.dromara.warm.flow.core.service.DefService;
import org.dromara.warm.flow.core.service.HisTaskService;
import org.dromara.warm.flow.core.service.InsService;
import org.dromara.warm.flow.core.service.TaskService;
import org.dromara.warm.flow.core.service.UserService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Warm-Flow adapter implementing {@link WorkflowPort} behind the {@code integrations/workflow/}
 * anti-corruption layer.
 */
@Component
public class WarmFlowWorkflowAdapter implements WorkflowPort {

    private static final String START_NODE = "start";
    private static final String END_NODE = "end";

    private final DefService defService;
    private final InsService insService;
    private final TaskService taskService;
    private final HisTaskService hisTaskService;
    private final UserService userService;

    public WarmFlowWorkflowAdapter(
            DefService defService,
            InsService insService,
            TaskService taskService,
            HisTaskService hisTaskService,
            UserService userService
    ) {
        this.defService = defService;
        this.insService = insService;
        this.taskService = taskService;
        this.hisTaskService = hisTaskService;
        this.userService = userService;
    }

    @Override
    @Transactional
    public PublishedDefinition publishLinearDefinition(String flowCode, String flowName, List<NodeRule> nodes) {
        if (flowCode == null || flowCode.isBlank()) {
            throw new IllegalArgumentException("flowCode must not be blank");
        }
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("nodes must not be empty");
        }
        Set<String> seenCodes = new LinkedHashSet<>();
        for (NodeRule node : nodes) {
            if (node == null || node.nodeCode() == null || node.nodeCode().isBlank() || !node.hasSingleApproverCategory()) {
                throw new IllegalArgumentException("Every workflow node must have a nodeCode and exactly one approver category (user, role, or position)");
            }
            String code = node.nodeCode().trim();
            if (START_NODE.equalsIgnoreCase(code) || END_NODE.equalsIgnoreCase(code) || !seenCodes.add(code)) {
                throw new IllegalArgumentException("Duplicate or reserved workflow nodeCode: " + code);
            }
        }

        List<NodeJson> nodeList = new ArrayList<>();
        NodeJson startNode = new NodeJson()
                .setNodeType(NodeType.START.getKey())
                .setNodeCode(START_NODE)
                .setNodeName("开始")
                .setSkipList(List.of(new SkipJson()
                        .setNowNodeCode(START_NODE)
                        .setNextNodeCode(nodes.getFirst().nodeCode())
                        .setSkipType(SkipType.PASS.getKey())));
        nodeList.add(startNode);

        for (int i = 0; i < nodes.size(); i++) {
            NodeRule rule = nodes.get(i);
            String nextCode = (i + 1 < nodes.size()) ? nodes.get(i + 1).nodeCode() : END_NODE;
            List<SkipJson> skips = List.of(new SkipJson()
                    .setNowNodeCode(rule.nodeCode())
                    .setNextNodeCode(nextCode)
                    .setSkipType(SkipType.PASS.getKey()));

            Set<String> flags = new LinkedHashSet<>();
            for (String userId : rule.userIds()) {
                flags.add("user:" + userId);
            }
            for (String roleId : rule.roleIds()) {
                flags.add("role:" + roleId);
            }
            for (String positionId : rule.positionIds()) {
                flags.add("position:" + positionId);
            }

            NodeJson betweenNode = new NodeJson()
                    .setNodeType(NodeType.BETWEEN.getKey())
                    .setNodeCode(rule.nodeCode())
                    .setNodeName(rule.nodeName())
                    .setPermissionFlag(String.join("@@", flags))
                    .setSkipList(skips);
            nodeList.add(betweenNode);
        }

        nodeList.add(new NodeJson()
                .setNodeType(NodeType.END.getKey())
                .setNodeCode(END_NODE)
                .setNodeName("结束"));

        DefJson defJson = new DefJson()
                .setFlowCode(flowCode.trim())
                .setFlowName(flowName == null || flowName.isBlank() ? flowCode.trim() : flowName.trim())
                .setNodeList(nodeList);

        Definition definition = defService.importDef(defJson);
        defService.publish(definition.getId());
        Definition published = defService.getById(definition.getId());
        return new PublishedDefinition(published.getId(), published.getFlowCode(), published.getVersion());
    }

    @Override
    @Transactional
    public InstanceSnapshot start(String flowCode, String businessId, String initiatorUserId) {
        FlowParams params = FlowParams.build()
                .flowCode(flowCode)
                .handler(initiatorUserId);
        Instance instance = insService.start(businessId, params);
        return toSnapshot(instance, flowCode);
    }

    @Override
    @Transactional
    public InstanceSnapshot approve(long taskId, String approverUserId, Set<String> permissionFlags, String comment) {
        FlowParams params = FlowParams.build()
                .handler(approverUserId)
                .permissionFlag(new ArrayList<>(permissionFlags == null ? Set.of() : permissionFlags))
                .skipType(SkipType.PASS.getKey())
                .message(comment);
        Instance instance = taskService.skip(taskId, params);
        return toSnapshot(instance, null);
    }

    @Override
    @Transactional
    public InstanceSnapshot reject(long taskId, String approverUserId, Set<String> permissionFlags, String comment) {
        FlowParams params = FlowParams.build()
                .handler(approverUserId)
                .permissionFlag(new ArrayList<>(permissionFlags == null ? Set.of() : permissionFlags))
                .flowStatus(FlowStatus.REJECT.getKey())
                .hisStatus(FlowStatus.REJECT.getKey())
                .message(comment);
        Instance instance = taskService.termination(taskId, params);
        return toSnapshot(instance, null);
    }

    @Override
    public List<TaskView> listActiveTasks(String flowCode, Set<String> permissionFlags) {
        if (flowCode == null || flowCode.isBlank() || permissionFlags == null || permissionFlags.isEmpty()) {
            return List.of();
        }
        List<Definition> definitions = defService.getByFlowCode(flowCode);
        if (definitions == null || definitions.isEmpty()) {
            return List.of();
        }
        List<Long> defIds = definitions.stream().map(Definition::getId).toList();
        List<Instance> instances = insService.listByDefIds(defIds);
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        Map<Long, Instance> activeInstances = new LinkedHashMap<>();
        for (Instance instance : instances) {
            if (isInstanceActive(instance)) {
                activeInstances.put(instance.getId(), instance);
            }
        }
        if (activeInstances.isEmpty()) {
            return List.of();
        }

        List<Task> allTasks = new ArrayList<>();
        for (Long insId : activeInstances.keySet()) {
            List<Task> tasks = taskService.getByInsId(insId);
            if (tasks != null) {
                allTasks.addAll(tasks);
            }
        }
        if (allTasks.isEmpty()) {
            return List.of();
        }

        List<Long> taskIds = allTasks.stream().map(Task::getId).toList();
        List<User> users = userService.getByAssociateds(taskIds);
        Map<Long, Set<String>> taskFlags = new LinkedHashMap<>();
        if (users != null) {
            for (User user : users) {
                if (user.getProcessedBy() != null && !user.getProcessedBy().isBlank()) {
                    taskFlags.computeIfAbsent(user.getAssociated(), ignored -> new LinkedHashSet<>())
                            .add(user.getProcessedBy());
                }
            }
        }

        List<TaskView> matched = new ArrayList<>();
        for (Task task : allTasks) {
            Set<String> flags = taskFlags.getOrDefault(task.getId(), Set.of());
            if (!Collections.disjoint(flags, permissionFlags)) {
                Instance instance = activeInstances.get(task.getInstanceId());
                matched.add(new TaskView(
                        task.getId(),
                        task.getInstanceId(),
                        task.getDefinitionId(),
                        instance != null ? instance.getBusinessId() : task.getBusinessId(),
                        task.getNodeCode(),
                        task.getNodeName(),
                        flags
                ));
            }
        }
        return List.copyOf(matched);
    }

    @Override
    public Optional<TaskView> findActiveTask(String flowCode, long taskId, Set<String> permissionFlags) {
        if (flowCode == null || flowCode.isBlank() || permissionFlags == null || permissionFlags.isEmpty()) {
            return Optional.empty();
        }
        Task task = taskService.getById(taskId);
        if (task == null) {
            return Optional.empty();
        }
        Definition def = defService.getById(task.getDefinitionId());
        if (def == null || !flowCode.equals(def.getFlowCode())) {
            return Optional.empty();
        }
        Instance instance = insService.getById(task.getInstanceId());
        if (instance == null || !isInstanceActive(instance)) {
            return Optional.empty();
        }
        List<User> users = userService.getByAssociateds(List.of(taskId));
        Set<String> flags = new LinkedHashSet<>();
        if (users != null) {
            for (User user : users) {
                if (user.getProcessedBy() != null && !user.getProcessedBy().isBlank()) {
                    flags.add(user.getProcessedBy());
                }
            }
        }
        if (Collections.disjoint(flags, permissionFlags)) {
            return Optional.empty();
        }
        return Optional.of(new TaskView(
                task.getId(),
                task.getInstanceId(),
                task.getDefinitionId(),
                instance.getBusinessId(),
                task.getNodeCode(),
                task.getNodeName(),
                flags
        ));
    }

    @Override
    public List<HistoryEntry> listHistory(long instanceId) {
        List<HisTask> history = hisTaskService.getByInsId(instanceId);
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        return history.stream()
                .map(entry -> new HistoryEntry(
                        entry.getId(),
                        entry.getInstanceId(),
                        entry.getNodeCode(),
                        entry.getNodeName(),
                        entry.getApprover(),
                        entry.getSkipType(),
                        entry.getMessage(),
                        entry.getCreateTime() == null ? Instant.EPOCH : entry.getCreateTime().toInstant()
                ))
                .toList();
    }

    @Override
    public long countActiveInstances(String flowCode) {
        if (flowCode == null || flowCode.isBlank()) {
            return 0L;
        }
        List<Definition> definitions = defService.getByFlowCode(flowCode);
        if (definitions == null || definitions.isEmpty()) {
            return 0L;
        }
        List<Long> defIds = definitions.stream().map(Definition::getId).toList();
        List<Instance> instances = insService.listByDefIds(defIds);
        if (instances == null || instances.isEmpty()) {
            return 0L;
        }
        return instances.stream()
                .filter(WarmFlowWorkflowAdapter::isInstanceActive)
                .count();
    }

    private static boolean isInstanceActive(Instance instance) {
        if (instance == null) {
            return false;
        }
        String status = instance.getFlowStatus();
        return !Boolean.TRUE.equals(FlowStatus.isFinished(status))
                && !FlowStatus.REJECT.getKey().equals(status)
                && !FlowStatus.TERMINATE.getKey().equals(status);
    }

    private InstanceSnapshot toSnapshot(Instance instance, String fallbackFlowCode) {
        Objects.requireNonNull(instance, "instance");
        String flowCode = fallbackFlowCode;
        if (flowCode == null && instance.getDefinitionId() != null) {
            Definition def = defService.getById(instance.getDefinitionId());
            if (def != null) {
                flowCode = def.getFlowCode();
            }
        }
        boolean rejected = FlowStatus.REJECT.getKey().equals(instance.getFlowStatus());
        boolean completed = !rejected && (Boolean.TRUE.equals(FlowStatus.isFinished(instance.getFlowStatus()))
                || NodeType.isEnd(instance.getNodeType()));
        return new InstanceSnapshot(
                instance.getId(),
                instance.getDefinitionId(),
                flowCode,
                instance.getBusinessId(),
                instance.getNodeCode(),
                instance.getNodeName(),
                completed,
                rejected
        );
    }
}
