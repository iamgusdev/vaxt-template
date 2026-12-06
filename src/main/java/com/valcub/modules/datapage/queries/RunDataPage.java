package com.valcub.modules.datapage.queries;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.modules.datapage.repository.DataPageMapper;
import com.valcub.modules.datapage.repository.DataPageMapper.PageRow;
import com.valcub.modules.datapage.repository.DataPageMapper.ReleaseRow;
import com.valcub.shared.domain.DataScopePolicy;
import com.valcub.shared.domain.WorkflowAccessDecider;
import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;
import com.valcub.shared.domain.WorkflowAccessDecider.RecordStatus;
import com.valcub.shared.port.DataPageMenuBindingPort;
import com.valcub.shared.port.DataPageMenuBindingPort.Binding;
import com.valcub.shared.port.DatasetPort;
import com.valcub.shared.port.DatasetPort.DataScopeContext;
import com.valcub.shared.port.DatasetPort.RecordMeta;
import com.valcub.shared.port.UrlDataScopePort;
import com.valcub.shared.port.UrlDataScopePort.PositionScope;
import com.valcub.shared.port.UrlDataScopePort.RoleScope;
import com.valcub.shared.port.UrlDataScopePort.UrlDataScope;
import com.valcub.shared.port.WorkflowPort;
import com.valcub.shared.port.WorkflowPort.HistoryEntry;
import com.valcub.shared.port.WorkflowPort.InstanceSnapshot;
import com.valcub.shared.port.WorkflowPort.TaskView;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import com.valcub.vaxt.model.ResponseCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Runtime execution endpoints for published data pages (records CRUD + workflow actions).
 * Strictly {@code GET} / {@code POST} with zero path parameters.
 */
@RestController
public class RunDataPage {

    public record PublishedPageResponse(
            String pageId,
            String name,
            int version,
            String menuPath,
            JsonNode document,
            String dataScopePolicy,
            boolean workflowEnabled,
            List<NodeRule> workflowNodes
    ) {
    }

    public record RecordCreateRequest(
            @NotBlank String pageId,
            @NotNull Map<String, Object> payload
    ) {
    }

    public record RecordUpdateRequest(
            @NotBlank String pageId,
            @NotBlank String rowId,
            long revision,
            @NotNull Map<String, Object> payload
    ) {
    }

    public record RecordDeleteRequest(
            @NotBlank String pageId,
            @NotBlank String rowId,
            long revision
    ) {
    }

    public record WorkflowSubmitRequest(
            @NotBlank String pageId,
            @NotBlank String rowId
    ) {
    }

    public record WorkflowActionRequest(
            @NotBlank String pageId,
            @NotBlank String taskId,
            String comment
    ) {
    }

    public record WorkflowInstanceResponse(
            String instanceId,
            String definitionId,
            String flowCode,
            String businessId,
            String currentNodeCode,
            String currentNodeName,
            boolean completed,
            boolean rejected
    ) {
        static WorkflowInstanceResponse from(InstanceSnapshot s) {
            return new WorkflowInstanceResponse(
                    String.valueOf(s.instanceId()),
                    String.valueOf(s.definitionId()),
                    s.flowCode(),
                    s.businessId(),
                    s.currentNodeCode(),
                    s.currentNodeName(),
                    s.completed(),
                    s.rejected()
            );
        }
    }

    public record WorkflowTaskResponse(
            String taskId,
            String instanceId,
            String definitionId,
            String businessId,
            String nodeCode,
            String nodeName,
            Set<String> permissionFlags
    ) {
        static WorkflowTaskResponse from(TaskView t) {
            return new WorkflowTaskResponse(
                    String.valueOf(t.taskId()),
                    String.valueOf(t.instanceId()),
                    String.valueOf(t.definitionId()),
                    t.businessId(),
                    t.nodeCode(),
                    t.nodeName(),
                    t.permissionFlags()
            );
        }
    }

    public record WorkflowHistoryResponse(
            String historyId,
            String instanceId,
            String nodeCode,
            String nodeName,
            String approver,
            String action,
            String message,
            java.time.Instant createdAt
    ) {
        static WorkflowHistoryResponse from(HistoryEntry h) {
            return new WorkflowHistoryResponse(
                    String.valueOf(h.historyId()),
                    String.valueOf(h.instanceId()),
                    h.nodeCode(),
                    h.nodeName(),
                    h.approver(),
                    h.action(),
                    h.message(),
                    h.createdAt()
            );
        }
    }

    private record AuthorizedPage(
            PageRow page,
            ReleaseRow release,
            Binding binding,
            UrlDataScope scope,
            DataScopePolicy policy
    ) {
        DataScopeContext toDataScopeContext() {
            return new DataScopeContext(scope.userId(), scope.deptId(), scope.mergedOrgIds(), policy);
        }
    }

    private final DataPageMapper mapper;
    private final DataPageMenuBindingPort bindingPort;
    private final UrlDataScopePort urlDataScopePort;
    private final DatasetPort datasetPort;
    private final WorkflowPort workflowPort;
    private final ObjectMapper objectMapper;

    public RunDataPage(
            DataPageMapper mapper,
            DataPageMenuBindingPort bindingPort,
            UrlDataScopePort urlDataScopePort,
            DatasetPort datasetPort,
            WorkflowPort workflowPort,
            ObjectMapper objectMapper
    ) {
        this.mapper = mapper;
        this.bindingPort = bindingPort;
        this.urlDataScopePort = urlDataScopePort;
        this.datasetPort = datasetPort;
        this.workflowPort = workflowPort;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/data-pages/published")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PublishedPageResponse> published(
            @RequestParam String pageId
    ) {
        AuthorizedPage auth = authorize(pageId);
        return ApiResponse.ok(new PublishedPageResponse(
                auth.page().id(),
                auth.page().name(),
                auth.release().version(),
                auth.binding().menuPath(),
                readJson(auth.release().specJson()),
                auth.release().dataScopePolicy(),
                auth.release().workflowEnabled(),
                readNodes(auth.release().workflowNodesJson())
        ));
    }

    @GetMapping("/data-pages/records")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResult<Map<String, Object>>> queryRecords(
            @RequestParam String pageId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam Map<String, String> allParams
    ) {
        AuthorizedPage auth = authorize(pageId);
        Map<String, Object> filters = new LinkedHashMap<>();
        allParams.forEach((k, v) -> {
            if (!"pageId".equals(k) && !"page".equals(k) && !"size".equals(k)) {
                filters.put(k, v);
            }
        });
        PageResult<Map<String, Object>> result = datasetPort.queryRecords(
                auth.release().datasetId(), filters, new PageQuery(page, size), auth.toDataScopeContext());
        return ApiResponse.ok(result);
    }

    @PostMapping("/data-pages/records/create")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<Map<String, String>> createRecord(
            @Valid @RequestBody RecordCreateRequest req
    ) {
        AuthorizedPage auth = authorize(req.pageId());
        Map<String, Object> sanitized = sanitizePayload(req.payload());
        String rowId = datasetPort.createRecord(auth.release().datasetId(), sanitized, auth.toDataScopeContext());
        return ApiResponse.ok(Map.of("id", rowId));
    }

    @PostMapping("/data-pages/records/update")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<Void> updateRecord(
            @Valid @RequestBody RecordUpdateRequest req
    ) {
        AuthorizedPage auth = authorize(req.pageId());
        RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), req.rowId())
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或无权操作"));
        if (!WorkflowAccessDecider.canMutateRecord(
                auth.release().workflowEnabled(), meta.workflowStatus(), auth.scope().userId(), meta.creatorId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "当前审批状态下不允许修改记录");
        }
        datasetPort.updateRecord(
                auth.release().datasetId(), req.rowId(), req.revision(),
                sanitizePayload(req.payload()), auth.toDataScopeContext()
        );
        return ApiResponse.ok(null);
    }

    @PostMapping("/data-pages/records/delete")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<Void> deleteRecord(
            @Valid @RequestBody RecordDeleteRequest req
    ) {
        AuthorizedPage auth = authorize(req.pageId());
        RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), req.rowId())
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或无权操作"));
        if (!WorkflowAccessDecider.canMutateRecord(
                auth.release().workflowEnabled(), meta.workflowStatus(), auth.scope().userId(), meta.creatorId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "当前审批状态下不允许删除记录");
        }
        datasetPort.deleteRecord(auth.release().datasetId(), req.rowId(), req.revision(), auth.toDataScopeContext());
        return ApiResponse.ok(null);
    }

    @PostMapping("/data-pages/workflow/submit")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<WorkflowInstanceResponse> submitWorkflow(
            @Valid @RequestBody WorkflowSubmitRequest req
    ) {
        AuthorizedPage auth = authorize(req.pageId());
        requireWorkflowEnabled(auth.release());
        RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), req.rowId())
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或无权操作"));
        if (!auth.policy().allowsRecord(
                auth.scope().userId(), auth.scope().deptId(), auth.scope().mergedOrgIds(), meta.creatorId(), meta.orgId())
                || !WorkflowAccessDecider.canSubmit(meta.workflowStatus(), auth.scope().userId(), meta.creatorId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "当前记录状态或数据范围不允许提交审批");
        }
        InstanceSnapshot snapshot = workflowPort.start(
                auth.release().workflowFlowCode(), req.rowId(), auth.scope().userId());
        datasetPort.updateWorkflowState(
                auth.release().datasetId(), req.rowId(), RecordStatus.PENDING, snapshot.instanceId());
        return ApiResponse.ok(WorkflowInstanceResponse.from(snapshot));
    }

    @PostMapping("/data-pages/workflow/approve")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<WorkflowInstanceResponse> approveWorkflow(
            @Valid @RequestBody WorkflowActionRequest req
    ) {
        return handleWorkflowDecision(req, true);
    }

    @PostMapping("/data-pages/workflow/reject")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<WorkflowInstanceResponse> rejectWorkflow(
            @Valid @RequestBody WorkflowActionRequest req
    ) {
        return handleWorkflowDecision(req, false);
    }

    @GetMapping("/data-pages/workflow/tasks")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WorkflowTaskResponse>> listTasks(
            @RequestParam String pageId,
            @RequestParam(defaultValue = "todo") String tab
    ) {
        AuthorizedPage auth = authorize(pageId);
        requireWorkflowEnabled(auth.release());
        Set<String> flags = actorPermissionFlags(auth.scope());
        List<TaskView> candidates = workflowPort.listActiveTasks(auth.release().workflowFlowCode(), flags);
        Map<Long, List<NodeRule>> nodeRuleCache = new LinkedHashMap<>();
        List<WorkflowTaskResponse> authorized = candidates.stream().filter(task -> {
            NodeRule nodeRule = findNodeRuleForDefinition(task.definitionId(), task.nodeCode(), nodeRuleCache);
            RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), task.businessId()).orElse(null);
            return meta != null && WorkflowAccessDecider.canActOnNode(auth.scope(), nodeRule, meta.orgId());
        }).map(WorkflowTaskResponse::from).toList();
        return ApiResponse.ok(authorized);
    }

    @GetMapping("/data-pages/workflow/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WorkflowHistoryResponse>> listHistory(
            @RequestParam String pageId,
            @RequestParam String rowId
    ) {
        AuthorizedPage auth = authorize(pageId);
        requireWorkflowEnabled(auth.release());
        RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), rowId)
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或无权查看"));
        boolean allowed = auth.policy().allowsRecord(
                auth.scope().userId(), auth.scope().deptId(), auth.scope().mergedOrgIds(), meta.creatorId(), meta.orgId())
                || auth.scope().userId().equals(meta.creatorId());
        if (!allowed) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "无权查看该记录审批历史");
        }
        if (meta.workflowInstanceId() == null) {
            return ApiResponse.ok(List.of());
        }
        return ApiResponse.ok(workflowPort.listHistory(meta.workflowInstanceId()).stream()
                .map(WorkflowHistoryResponse::from)
                .toList());
    }

    private ApiResponse<WorkflowInstanceResponse> handleWorkflowDecision(
            WorkflowActionRequest req,
            boolean approve
    ) {
        long taskId;
        try {
            taskId = Long.parseLong(req.taskId().trim());
        } catch (NumberFormatException ex) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "待办任务 ID 格式无效");
        }
        AuthorizedPage auth = authorize(req.pageId());
        requireWorkflowEnabled(auth.release());
        Set<String> flags = actorPermissionFlags(auth.scope());
        TaskView task = workflowPort.findActiveTask(auth.release().workflowFlowCode(), taskId, flags)
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "待办任务不存在或无权审批"));

        RecordMeta meta = datasetPort.findRecordMeta(auth.release().datasetId(), task.businessId())
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "关联记录不存在"));
        NodeRule nodeRule = findNodeRuleForDefinition(task.definitionId(), task.nodeCode(), new LinkedHashMap<>());
        if (!WorkflowAccessDecider.canActOnNode(auth.scope(), nodeRule, meta.orgId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "当前身份或机构范围无权审批此任务");
        }

        InstanceSnapshot snapshot = approve
                ? workflowPort.approve(taskId, auth.scope().userId(), flags, req.comment())
                : workflowPort.reject(taskId, auth.scope().userId(), flags, req.comment());

        if (snapshot.completed()) {
            datasetPort.updateWorkflowState(
                    auth.release().datasetId(), task.businessId(), RecordStatus.APPROVED, snapshot.instanceId());
        } else if (snapshot.rejected()) {
            datasetPort.updateWorkflowState(
                    auth.release().datasetId(), task.businessId(), RecordStatus.REJECTED, snapshot.instanceId());
        }
        return ApiResponse.ok(WorkflowInstanceResponse.from(snapshot));
    }

    private AuthorizedPage authorize(String pageId) {
        PageRow page = mapper.selectById(pageId);
        Binding binding = bindingPort.findActiveByPageId(pageId).orElse(null);
        if (page == null || page.publishedReleaseId() == null || binding == null) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "无权访问目标页面");
        }
        ReleaseRow release = mapper.selectReleaseById(page.publishedReleaseId());
        if (release == null) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "无权访问目标页面");
        }
        UrlDataScope scope = urlDataScopePort.resolve(binding.menuPath())
                .filter(s -> binding.menuId().equals(s.menuId()))
                .orElseThrow(() -> new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "无权访问目标页面"));
        DataScopePolicy policy = DataScopePolicy.of(DataScopePolicy.Kind.valueOf(release.dataScopePolicy()));
        return new AuthorizedPage(page, release, binding, scope, policy);
    }

    private void requireWorkflowEnabled(ReleaseRow release) {
        if (!release.workflowEnabled() || release.workflowFlowCode() == null) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "当前页面未启用工作流");
        }
    }

    private NodeRule findNodeRuleForDefinition(
            long definitionId,
            String nodeCode,
            Map<Long, List<NodeRule>> cache
    ) {
        List<NodeRule> rules = cache.computeIfAbsent(definitionId, defId -> {
            ReleaseRow release = mapper.selectReleaseByWorkflowDefId(defId);
            return release == null ? List.of() : readNodes(release.workflowNodesJson());
        });
        return rules.stream()
                .filter(node -> nodeCode.equals(node.nodeCode()))
                .findFirst()
                .orElse(null);
    }

    private Set<String> actorPermissionFlags(UrlDataScope scope) {
        Set<String> roleIds = scope.roles().stream().map(RoleScope::roleId).collect(Collectors.toSet());
        Set<String> posIds = scope.positions().stream().map(PositionScope::positionId).collect(Collectors.toSet());
        return WorkflowPort.toPermissionFlags(scope.userId(), roleIds, posIds);
    }

    private Map<String, Object> sanitizePayload(Map<String, Object> raw) {
        Map<String, Object> clean = new LinkedHashMap<>(raw);
        clean.remove("workflowStatus");
        clean.remove("workflowInstanceId");
        clean.remove("revision");
        clean.remove("createBy");
        return clean;
    }

    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new BizException(ResponseCode.SYS_INTERNAL_ERROR.code(), "页面文档解析失败");
        }
    }

    private List<NodeRule> readNodes(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
