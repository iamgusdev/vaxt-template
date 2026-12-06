package com.valcub.modules.datapage.commands;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.modules.datapage.repository.DataPageMapper;
import com.valcub.modules.datapage.repository.DataPageMapper.PageRow;
import com.valcub.modules.datapage.repository.DataPageMapper.ReleaseRow;
import com.valcub.modules.datapage.repository.DataPageMapper.TagRow;
import com.valcub.shared.domain.DataScopePolicy;
import com.valcub.shared.domain.WorkflowAccessDecider;
import com.valcub.shared.domain.WorkflowAccessDecider.NodeRule;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.shared.port.DataPageMenuBindingPort;
import com.valcub.shared.port.DataPageMenuBindingPort.Binding;
import com.valcub.shared.port.DatasetPort;
import com.valcub.shared.port.DatasetPort.DatasetDescriptor;
import com.valcub.shared.port.UserReadPort;
import com.valcub.shared.port.WorkflowPort;
import com.valcub.shared.port.WorkflowPort.PublishedDefinition;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.model.ResponseCode;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Authoring, catalog, draft, publish, mountable, and menu-binding endpoints for data pages.
 * All endpoints strictly use {@code GET} or {@code POST} with zero path parameters.
 */
@RestController
public class ManageDataPages {

    public record CatalogItem(
            String pageId,
            String name,
            String datasetId,
            List<String> tags,
            long draftRevision,
            int publishedVersion,
            boolean pendingPublish,
            String menuPath,
            Instant updateTime
    ) {
    }

    public record DraftResponse(
            String pageId,
            String name,
            String datasetId,
            String datasetRevision,
            JsonNode document,
            String dataScopePolicy,
            boolean workflowEnabled,
            List<NodeRule> workflowNodes,
            List<String> tags,
            long draftRevision,
            int publishedVersion
    ) {
    }

    public record CreateRequest(
            @NotBlank String datasetId,
            @NotBlank String name,
            @NotNull JsonNode document,
            String dataScopePolicy,
            Boolean workflowEnabled,
            List<NodeRule> workflowNodes,
            List<String> tags,
            String idempotencyKey
    ) {
    }

    public record SaveDraftRequest(
            @NotBlank String pageId,
            @NotNull JsonNode document,
            String dataScopePolicy,
            Boolean workflowEnabled,
            List<NodeRule> workflowNodes,
            long revision
    ) {
    }

    public record UpdateMetadataRequest(
            @NotBlank String pageId,
            @NotBlank String name,
            List<String> tags,
            long revision
    ) {
    }

    public record PublishRequest(
            @NotBlank String pageId,
            long revision,
            boolean bindToMenu,
            String parentMenuId,
            String menuName,
            String idempotencyKey
    ) {
    }

    public record BindRequest(
            @NotBlank String pageId,
            String parentMenuId,
            @Size(max = 100) String menuName
    ) {
    }

    public record UnbindRequest(
            @NotBlank String pageId,
            @NotBlank String menuId,
            long revision
    ) {
    }

    public record PublicationResponse(
            String pageId,
            int publishedVersion,
            String menuId,
            String menuPath,
            long bindingRevision,
            boolean mounted,
            boolean workflowEnabled,
            String workflowFlowCode
    ) {
    }

    public record MountablePageItem(
            String pageId,
            String name,
            int publishedVersion,
            String canonicalPath,
            boolean mounted,
            String menuId
    ) {
    }

    public record ApproverOption(String id, String code, String name) {
    }

    private final DataPageMapper mapper;
    private final DatasetPort datasetPort;
    private final DataPageMenuBindingPort bindingPort;
    private final WorkflowPort workflowPort;
    private final UserReadPort userReadPort;
    private final DataPageSpecValidator specValidator;
    private final ObjectMapper objectMapper;
    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;

    public ManageDataPages(
            DataPageMapper mapper,
            DatasetPort datasetPort,
            DataPageMenuBindingPort bindingPort,
            WorkflowPort workflowPort,
            UserReadPort userReadPort,
            DataPageSpecValidator specValidator,
            ObjectMapper objectMapper,
            IdGenerator idGenerator,
            ClockProvider clockProvider
    ) {
        this.mapper = mapper;
        this.datasetPort = datasetPort;
        this.bindingPort = bindingPort;
        this.workflowPort = workflowPort;
        this.userReadPort = userReadPort;
        this.specValidator = specValidator;
        this.objectMapper = objectMapper;
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
    }

    @GetMapping("/data-pages")
    @PreAuthorize("hasAuthority('data-pages:query')")
    public ApiResponse<PageResult<CatalogItem>> catalog(
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PageQuery pageQuery = new PageQuery(page, size);
        String cleanTag = (tag == null || tag.isBlank()) ? null : tag.trim();
        String escapedKeyword = (keyword == null || keyword.isBlank()) ? null : SqlLikeUtils.escape(keyword.trim());
        long total = mapper.countCatalog(cleanTag, escapedKeyword);
        if (total == 0L) {
            return ApiResponse.ok(PageResult.empty(pageQuery));
        }
        List<PageRow> rows = mapper.selectCatalog(cleanTag, escapedKeyword, Math.toIntExact(pageQuery.offset()), pageQuery.size());
        List<String> pageIds = rows.stream().map(PageRow::id).toList();
        Map<String, List<String>> tagsByPage = new LinkedHashMap<>();
        for (TagRow row : mapper.selectTagsByPageIds(pageIds)) {
            tagsByPage.computeIfAbsent(row.pageId(), ignored -> new ArrayList<>()).add(row.tag());
        }
        Map<String, Binding> bindingsByPage = bindingPort.findActiveByPageIds(pageIds);
        List<String> releaseIds = rows.stream()
                .map(PageRow::publishedReleaseId)
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();
        Map<String, ReleaseRow> releasesById = new LinkedHashMap<>();
        if (!releaseIds.isEmpty()) {
            for (ReleaseRow release : mapper.selectReleasesByIds(releaseIds)) {
                releasesById.put(release.id(), release);
            }
        }

        List<CatalogItem> items = rows.stream().map(row -> {
            Binding binding = bindingsByPage.get(row.id());
            boolean pendingPublish = row.publishedVersion() > 0 && isPendingPublish(row, releasesById.get(row.publishedReleaseId()));
            return new CatalogItem(
                    row.id(),
                    row.name(),
                    row.datasetId(),
                    tagsByPage.getOrDefault(row.id(), List.of()),
                    row.draftRevision(),
                    row.publishedVersion(),
                    pendingPublish,
                    binding != null ? binding.menuPath() : null,
                    row.updateTime()
            );
        }).toList();
        return ApiResponse.ok(PageResult.of(items, total, pageQuery));
    }

    @PostMapping("/data-pages/create")
    @PreAuthorize("hasAuthority('data-pages:create')")
    @Transactional
    public ApiResponse<DraftResponse> create(
            @Valid @RequestBody CreateRequest req,
            CurrentUser actor
    ) {
        String actorId = actor.userId();
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            String key = "create:" + actorId + ":" + req.idempotencyKey().trim();
            String existingId = mapper.selectIdempotencyResult(key);
            if (existingId != null) {
                PageRow existing = mapper.selectById(existingId);
                if (existing != null) {
                    return ApiResponse.ok(toDraftResponse(existing));
                }
            }
        }

        DatasetDescriptor dataset = datasetPort.findDataset(req.datasetId(), actorId, actor.roles())
                .orElseThrow(() -> new BizException(ResponseCode.SYS_NOT_FOUND.code(), "数据集不存在"));
        String docJson = writeJson(req.document());
        specValidator.parseAndValidate(docJson, dataset);
        DataScopePolicy.Kind policy = parsePolicy(req.dataScopePolicy());
        boolean wfEnabled = Boolean.TRUE.equals(req.workflowEnabled());
        List<NodeRule> wfNodes = sanitizeNodes(wfEnabled, req.workflowNodes());

        String pageId = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        mapper.insertPage(
                pageId, req.name().trim(), dataset.datasetId(), dataset.revision(),
                docJson, policy.name(), wfEnabled, writeJson(wfNodes), actorId, now
        );
        saveTags(pageId, req.tags());
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            mapper.insertIdempotency("create:" + actorId + ":" + req.idempotencyKey().trim(), pageId, now);
        }
        return ApiResponse.ok(toDraftResponse(mapper.selectById(pageId)));
    }

    @GetMapping("/data-pages/draft")
    @PreAuthorize("hasAuthority('data-pages:query')")
    public ApiResponse<DraftResponse> getDraft(@RequestParam String pageId) {
        PageRow row = mapper.selectById(pageId);
        if (row == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        return ApiResponse.ok(toDraftResponse(row));
    }

    @PostMapping("/data-pages/draft/save")
    @PreAuthorize("hasAuthority('data-pages:update')")
    @Transactional
    public ApiResponse<DraftResponse> saveDraft(
            @Valid @RequestBody SaveDraftRequest req,
            CurrentUser actor
    ) {
        String actorId = actor.userId();
        PageRow current = mapper.selectById(req.pageId());
        if (current == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        DatasetDescriptor dataset = datasetPort.findDataset(current.datasetId(), actorId, actor.roles())
                .orElseThrow(() -> new BizException(ResponseCode.SYS_NOT_FOUND.code(), "数据集不存在"));
        String docJson = writeJson(req.document());
        specValidator.parseAndValidate(docJson, dataset);
        DataScopePolicy.Kind policy = parsePolicy(req.dataScopePolicy() != null ? req.dataScopePolicy() : current.dataScopePolicy());
        boolean wfEnabled = req.workflowEnabled() != null ? req.workflowEnabled() : current.workflowEnabled();
        String wfNodesJson = !wfEnabled
                ? "[]"
                : (req.workflowNodes() == null ? current.workflowNodesJson() : writeJson(req.workflowNodes()));

        int updated = mapper.updateDraft(
                req.pageId(), docJson, policy.name(), wfEnabled, wfNodesJson,
                req.revision(), actorId, clockProvider.now()
        );
        if (updated == 0) {
            return ApiResponse.fail("BIZ_REVISION_CONFLICT", "草稿已被他人更新，请刷新后重试");
        }
        return ApiResponse.ok(toDraftResponse(mapper.selectById(req.pageId())));
    }

    @PostMapping("/data-pages/metadata/update")
    @PreAuthorize("hasAuthority('data-pages:update')")
    @Transactional
    public ApiResponse<DraftResponse> updateMetadata(
            @Valid @RequestBody UpdateMetadataRequest req,
            CurrentUser actor
    ) {
        PageRow current = mapper.selectById(req.pageId());
        if (current == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        int updated = mapper.updateMetadata(
                req.pageId(), req.name().trim(), req.revision(), actor.userId(), clockProvider.now());
        if (updated == 0) {
            return ApiResponse.fail("BIZ_REVISION_CONFLICT", "页面已被他人更新，请刷新后重试");
        }
        if (req.tags() != null) {
            saveTags(req.pageId(), req.tags());
        }
        return ApiResponse.ok(toDraftResponse(mapper.selectById(req.pageId())));
    }

    @PostMapping("/data-pages/publish")
    @PreAuthorize("hasAuthority('data-pages:publish')")
    @Transactional
    public ApiResponse<PublicationResponse> publish(
            @Valid @RequestBody PublishRequest req,
            CurrentUser actor,
            RequestContext ctx
    ) {
        String actorId = actor.userId();
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            String key = "publish:" + req.pageId() + ":" + req.idempotencyKey().trim();
            String existingReleaseId = mapper.selectIdempotencyResult(key);
            if (existingReleaseId != null) {
                return ApiResponse.ok(buildPublication(req.pageId()));
            }
        }

        PageRow page = mapper.selectById(req.pageId());
        if (page == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        DatasetDescriptor dataset = datasetPort.findDataset(page.datasetId(), actorId, actor.roles())
                .orElseThrow(() -> new BizException(ResponseCode.SYS_NOT_FOUND.code(), "数据集不存在"));
        specValidator.parseAndValidate(page.draftSpecJson(), dataset);

        String flowCode = "dp_" + page.id();
        if (!page.workflowEnabled() && page.publishedReleaseId() != null) {
            ReleaseRow prev = mapper.selectReleaseById(page.publishedReleaseId());
            if (prev != null && prev.workflowEnabled()) {
                long activeCount = workflowPort.countActiveInstances(prev.workflowFlowCode());
                if (!WorkflowAccessDecider.canDisableWorkflow(activeCount)) {
                    throw new BizException("BIZ_WORKFLOW_ACTIVE_INSTANCES", "存在待审批记录，无法关闭工作流");
                }
            }
        }

        Long workflowDefId = null;
        String publishedFlowCode = null;
        if (page.workflowEnabled()) {
            List<NodeRule> nodes = readNodes(page.workflowNodesJson());
            if (nodes.isEmpty() || nodes.stream().anyMatch(n -> !n.hasSingleApproverCategory())) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "每个审批节点必须且只能选择人员、角色、岗位中的一种审批主体");
            }
            PublishedDefinition def = workflowPort.publishLinearDefinition(flowCode, page.name(), nodes);
            workflowDefId = def.definitionId();
            publishedFlowCode = def.flowCode();
        }

        int nextVersion = page.publishedVersion() + 1;
        String releaseId = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        mapper.insertRelease(
                releaseId, page.id(), nextVersion, page.datasetId(), page.datasetRevision(),
                page.draftSpecJson(), page.dataScopePolicy(), page.workflowEnabled(),
                page.workflowNodesJson(), workflowDefId, publishedFlowCode, actorId, now
        );
        int updated = mapper.markPublished(page.id(), nextVersion, releaseId, req.revision(), actorId, now);
        if (updated == 0) {
            throw new BizException("BIZ_REVISION_CONFLICT", "草稿修订已过期，请刷新后重新发布");
        }
        if (req.bindToMenu() && bindingPort.findActiveByPageId(page.id()).isEmpty()) {
            String menuName = (req.menuName() == null || req.menuName().isBlank()) ? page.name() : req.menuName().trim();
            bindingPort.bindNewMenu(page.id(), req.parentMenuId(), menuName, actorId, ctx.clientIp());
        }
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            mapper.insertIdempotency("publish:" + req.pageId() + ":" + req.idempotencyKey().trim(), releaseId, now);
        }
        return ApiResponse.ok(buildPublication(page.id()));
    }

    @GetMapping("/data-pages/publication")
    @PreAuthorize("hasAuthority('data-pages:query')")
    public ApiResponse<PublicationResponse> publication(@RequestParam String pageId) {
        if (mapper.selectById(pageId) == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        return ApiResponse.ok(buildPublication(pageId));
    }

    @GetMapping("/data-pages/mountable")
    @PreAuthorize("hasAnyAuthority('data-pages:query', 'menus:create', 'menus:update')")
    public ApiResponse<List<MountablePageItem>> mountable() {
        Map<String, Binding> bindingsByPage = new LinkedHashMap<>();
        for (Binding binding : bindingPort.listActiveBindings()) {
            bindingsByPage.put(binding.pageId(), binding);
        }
        List<MountablePageItem> items = mapper.selectPublishedPages().stream().map(page -> {
            Binding binding = bindingsByPage.get(page.id());
            return new MountablePageItem(
                    page.id(),
                    page.name(),
                    page.publishedVersion(),
                    DataPageMenuBindingPort.canonicalPath(page.id()),
                    binding != null,
                    binding != null ? binding.menuId() : null
            );
        }).toList();
        return ApiResponse.ok(items);
    }

    @PostMapping("/data-pages/menu-binding/bind")
    @PreAuthorize("hasAnyAuthority('data-pages:publish', 'menus:create')")
    @Transactional
    public ApiResponse<PublicationResponse> bind(
            @Valid @RequestBody BindRequest req,
            CurrentUser actor,
            RequestContext ctx
    ) {
        PageRow page = mapper.selectById(req.pageId());
        if (page == null) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据页面不存在");
        }
        if (page.publishedVersion() <= 0 || page.publishedReleaseId() == null) {
            return ApiResponse.fail("BIZ_PAGE_NOT_PUBLISHED", "仅已发布的数据页面支持挂载到菜单");
        }
        if (bindingPort.findActiveByPageId(page.id()).isPresent()) {
            return ApiResponse.fail("BIZ_PAGE_ALREADY_MOUNTED", "该数据页面已绑定菜单，请先解绑后再重新挂载");
        }
        String menuName = (req.menuName() == null || req.menuName().isBlank()) ? page.name() : req.menuName().trim();
        bindingPort.bindNewMenu(page.id(), req.parentMenuId(), menuName, actor.userId(), ctx.clientIp());
        return ApiResponse.ok(buildPublication(page.id()));
    }

    @PostMapping("/data-pages/menu-binding/unbind")
    @PreAuthorize("hasAuthority('data-pages:unbind')")
    @Transactional
    public ApiResponse<Boolean> unbind(@Valid @RequestBody UnbindRequest req) {
        boolean ok = bindingPort.unbind(req.pageId(), req.menuId(), req.revision());
        if (!ok) {
            return ApiResponse.fail("BIZ_REVISION_CONFLICT", "绑定状态已变化，请刷新后重试");
        }
        return ApiResponse.ok(true);
    }

    @GetMapping("/data-pages/workflow/approver-options")
    @PreAuthorize("hasAuthority('data-pages:update')")
    public ApiResponse<List<ApproverOption>> approverOptions(
            @RequestParam String kind,
            @RequestParam(required = false) String q
    ) {
        String normalizedKind = kind == null ? "" : kind.trim().toLowerCase();
        if ("user".equals(normalizedKind)) {
            String filter = (q == null || q.isBlank()) ? null : q.trim().toLowerCase();
            return ApiResponse.ok(userReadPort.listAllUsers().stream()
                    .filter(UserReadPort.UserSummary::enabled)
                    .filter(u -> filter == null
                            || (u.username() != null && u.username().toLowerCase().contains(filter))
                            || (u.fullName() != null && u.fullName().toLowerCase().contains(filter)))
                    .limit(100)
                    .map(u -> new ApproverOption(u.id(), u.username(), u.fullName()))
                    .toList());
        }
        if ("role".equals(normalizedKind) || "position".equals(normalizedKind)) {
            String escaped = (q == null || q.isBlank()) ? null : SqlLikeUtils.escape(q.trim());
            return ApiResponse.ok(mapper.selectAccessGroupsByKind(normalizedKind.toUpperCase(), escaped).stream()
                    .map(g -> new ApproverOption(g.id(), g.code(), g.name()))
                    .toList());
        }
        return ApiResponse.fail(ResponseCode.REQ_INVALID_PARAM, "不支持的审批主体类型");
    }

    private PublicationResponse buildPublication(String pageId) {
        PageRow page = mapper.selectById(pageId);
        Binding binding = bindingPort.findActiveByPageId(pageId).orElse(null);
        ReleaseRow release = page.publishedReleaseId() == null ? null : mapper.selectReleaseById(page.publishedReleaseId());
        return new PublicationResponse(
                page.id(),
                page.publishedVersion(),
                binding != null ? binding.menuId() : null,
                binding != null ? binding.menuPath() : null,
                binding != null ? binding.revision() : 0L,
                binding != null,
                release != null && release.workflowEnabled(),
                release != null ? release.workflowFlowCode() : null
        );
    }

    private boolean isPendingPublish(PageRow row, ReleaseRow release) {
        if (row.publishedReleaseId() == null || release == null) {
            return true;
        }
        String draftNodes = row.workflowNodesJson() == null ? "[]" : row.workflowNodesJson();
        String releaseNodes = release.workflowNodesJson() == null ? "[]" : release.workflowNodesJson();
        return !row.draftSpecJson().equals(release.specJson())
                || !row.dataScopePolicy().equals(release.dataScopePolicy())
                || row.workflowEnabled() != release.workflowEnabled()
                || !draftNodes.equals(releaseNodes);
    }

    private DraftResponse toDraftResponse(PageRow row) {
        return new DraftResponse(
                row.id(),
                row.name(),
                row.datasetId(),
                row.datasetRevision(),
                readJson(row.draftSpecJson()),
                row.dataScopePolicy(),
                row.workflowEnabled(),
                readNodes(row.workflowNodesJson()),
                mapper.selectTagsByPageId(row.id()),
                row.draftRevision(),
                row.publishedVersion()
        );
    }

    private void saveTags(String pageId, List<String> tags) {
        mapper.deleteTagsByPageId(pageId);
        if (tags == null || tags.isEmpty()) {
            return;
        }
        List<String> clean = tags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (!clean.isEmpty()) {
            mapper.insertTags(pageId, clean);
        }
    }

    private DataScopePolicy.Kind parsePolicy(String value) {
        if (value == null || value.isBlank()) {
            return DataScopePolicy.Kind.MENU_ORG_SCOPE;
        }
        try {
            return DataScopePolicy.Kind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "不支持的数据范围策略: " + value);
        }
    }

    private List<NodeRule> sanitizeNodes(boolean wfEnabled, List<NodeRule> nodes) {
        if (!wfEnabled || nodes == null) {
            return List.of();
        }
        for (NodeRule node : nodes) {
            if (node == null) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "审批节点不能为空");
            }
            int categories = (node.userIds().isEmpty() ? 0 : 1)
                    + (node.roleIds().isEmpty() ? 0 : 1)
                    + (node.positionIds().isEmpty() ? 0 : 1);
            if (categories > 1) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "每个审批节点只能选择人员、角色、岗位中的一种，不能同时混选");
            }
        }
        return nodes;
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "JSON 序列化失败");
        }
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
