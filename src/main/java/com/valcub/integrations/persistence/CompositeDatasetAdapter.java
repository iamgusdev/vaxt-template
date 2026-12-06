package com.valcub.integrations.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.integrations.persistence.DatasetMapper.DatasetRow;
import com.valcub.shared.domain.DataScopePolicy;
import com.valcub.shared.domain.WorkflowAccessDecider.RecordStatus;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.shared.port.DatasetPort;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import com.valcub.vaxt.model.ResponseCode;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Built-in DatasetPort implementation backed by {@code biz_product_category} (CRUD) and a
 * read-only reference dataset ({@code purchase-reconciliation}).
 */
@Component
public class CompositeDatasetAdapter implements DatasetPort {

    public static final String PRODUCT_CATEGORIES_ID = "product-categories";
    public static final String PURCHASE_RECONCILIATION_ID = "purchase-reconciliation";

    private static final DatasetDescriptor PRODUCT_CATEGORIES = new DatasetDescriptor(
            PRODUCT_CATEGORIES_ID,
            "商品分类",
            "rev-1",
            "id",
            "orgId",
            "createBy",
            new Capabilities(true, true, true, true),
            List.of(
                    new FieldDescriptor("code", "分类编码", "string", true, true, true, true, true, null),
                    new FieldDescriptor("name", "分类名称", "string", true, true, true, true, true, null),
                    new FieldDescriptor("sortOrder", "排序", "number", false, true, true, true, false, null),
                    new FieldDescriptor("enabled", "状态", "boolean", false, true, true, true, false, null),
                    new FieldDescriptor("orgId", "所属机构", "string", false, true, true, true, false, null,
                            DatasetPort.VAR_CURRENT_USER_ORG_ID, true)
            )
    );

    private static final DatasetDescriptor PURCHASE_RECONCILIATION = new DatasetDescriptor(
            PURCHASE_RECONCILIATION_ID,
            "采购对账",
            "rev-1",
            null,
            "orgId",
            null,
            new Capabilities(true, false, false, false),
            List.of(
                    new FieldDescriptor("billNo", "对账单号", "string", true, true, false, false, false, null),
                    new FieldDescriptor("supplier", "供应商", "string", true, true, false, false, false, null),
                    new FieldDescriptor("orgId", "所属机构", "string", false, true, false, false, false, null)
            )
    );

    private static final List<Map<String, Object>> READONLY_ROWS = List.of(
            Map.of("billNo", "PO-2026-001", "supplier", "华东供应链", "orgId", "org-root"),
            Map.of("billNo", "PO-2026-002", "supplier", "华北物流", "orgId", "org-root")
    );

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Pattern SAFE_DATASET_ID = Pattern.compile("^[a-zA-Z0-9_-]{2,64}$");

    private final ProductCategoryMapper productCategoryMapper;
    private final DatasetMapper datasetMapper;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;

    public CompositeDatasetAdapter(
            ProductCategoryMapper productCategoryMapper,
            DatasetMapper datasetMapper,
            JdbcTemplate jdbcTemplate,
            DataSource dataSource,
            ObjectMapper objectMapper,
            IdGenerator idGenerator,
            ClockProvider clockProvider
    ) {
        this.productCategoryMapper = productCategoryMapper;
        this.datasetMapper = datasetMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
    }

    @Override
    public List<DatasetDescriptor> listDatasets(String actorUserId, Set<String> authorities) {
        List<DatasetDescriptor> all = new ArrayList<>();
        all.add(PRODUCT_CATEGORIES);
        all.add(PURCHASE_RECONCILIATION);
        for (DatasetRow row : datasetMapper.selectAll()) {
            all.add(toDescriptor(row));
        }
        return List.copyOf(all);
    }

    @Override
    public Optional<DatasetDescriptor> findDataset(String datasetId, String actorUserId, Set<String> authorities) {
        if (PRODUCT_CATEGORIES_ID.equals(datasetId)) {
            return Optional.of(PRODUCT_CATEGORIES);
        }
        if (PURCHASE_RECONCILIATION_ID.equals(datasetId)) {
            return Optional.of(PURCHASE_RECONCILIATION);
        }
        DatasetRow custom = datasetMapper.selectByDatasetId(datasetId);
        return custom == null ? Optional.empty() : Optional.of(toDescriptor(custom));
    }

    @Override
    public PageResult<Map<String, Object>> queryRecords(
            String datasetId,
            Map<String, Object> filters,
            PageQuery pageQuery,
            DataScopeContext scope
    ) {
        if (PRODUCT_CATEGORIES_ID.equals(datasetId)) {
            String code = escapeFilter(filters, "code");
            String name = escapeFilter(filters, "name");
            String mode = resolveScopeMode(scope);
            if ("DENY".equals(mode)) {
                return PageResult.empty(pageQuery);
            }
            long total = productCategoryMapper.countPage(
                    code, name, mode, scope.userId(), scope.deptId(), scope.mergedOrgIds());
            if (total == 0L) {
                return PageResult.empty(pageQuery);
            }
            List<Map<String, Object>> items = productCategoryMapper.selectPage(
                            code, name, mode, scope.userId(), scope.deptId(), scope.mergedOrgIds(),
                            Math.toIntExact(pageQuery.offset()), pageQuery.size())
                    .stream()
                    .map(this::toMap)
                    .toList();
            return PageResult.of(items, total, pageQuery);
        }
        if (PURCHASE_RECONCILIATION_ID.equals(datasetId)) {
            String billNo = rawFilter(filters, "billNo");
            String supplier = rawFilter(filters, "supplier");
            List<Map<String, Object>> filtered = READONLY_ROWS.stream()
                    .filter(row -> scope.policy().allowsRecord(
                            scope.userId(), scope.deptId(), scope.mergedOrgIds(), null, String.valueOf(row.get("orgId"))))
                    .filter(row -> billNo == null || String.valueOf(row.get("billNo")).contains(billNo))
                    .filter(row -> supplier == null || String.valueOf(row.get("supplier")).contains(supplier))
                    .toList();
            int start = Math.min(Math.toIntExact(pageQuery.offset()), filtered.size());
            int end = Math.min(start + pageQuery.size(), filtered.size());
            return PageResult.of(filtered.subList(start, end), filtered.size(), pageQuery);
        }
        DatasetRow custom = datasetMapper.selectByDatasetId(datasetId);
        if (custom != null) {
            return queryCustomDataset(custom, filters, pageQuery);
        }
        throw new BizException(ResponseCode.SYS_NOT_FOUND.code(), "数据集不存在");
    }

    @Override
    public Optional<RecordMeta> findRecordMeta(String datasetId, String rowId) {
        if (!PRODUCT_CATEGORIES_ID.equals(datasetId) || rowId == null || rowId.isBlank()) {
            return Optional.empty();
        }
        ProductCategoryMapper.Row row = productCategoryMapper.selectById(rowId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new RecordMeta(
                row.id(),
                row.orgId(),
                row.createBy(),
                RecordStatus.valueOf(row.workflowStatus()),
                row.workflowInstanceId(),
                row.revision()
        ));
    }

    @Override
    public String createRecord(String datasetId, Map<String, Object> payload, DataScopeContext scope) {
        requireProductCategory(datasetId);
        Map<String, Object> resolvedPayload = applySessionDefaults(PRODUCT_CATEGORIES, payload, scope);
        String code = requireText(resolvedPayload, "code", "分类编码不能为空");
        String name = requireText(resolvedPayload, "name", "分类名称不能为空");
        String orgId = optionalText(resolvedPayload, "orgId");
        if (orgId == null || orgId.isBlank() || !scope.policy().allowsRecord(
                scope.userId(), scope.deptId(), scope.mergedOrgIds(), scope.userId(), orgId)) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "目标机构超出当前数据范围");
        }
        int sortOrder = parseInt(resolvedPayload.get("sortOrder"), 0);
        boolean enabled = parseBoolean(resolvedPayload.get("enabled"), true);
        String id = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        try {
            productCategoryMapper.insert(id, code, name, sortOrder, enabled, orgId, scope.userId(), now);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DATASET_DUPLICATE_KEY", "分类编码已存在");
        }
    }

    @Override
    public void updateRecord(
            String datasetId,
            String rowId,
            long expectedRevision,
            Map<String, Object> payload,
            DataScopeContext scope
    ) {
        requireProductCategory(datasetId);
        ProductCategoryMapper.Row current = productCategoryMapper.selectById(rowId);
        if (current == null || !scope.policy().allowsRecord(
                scope.userId(), scope.deptId(), scope.mergedOrgIds(), current.createBy(), current.orgId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或超出数据范围");
        }
        String code = requireText(payload, "code", "分类编码不能为空");
        String name = requireText(payload, "name", "分类名称不能为空");
        String orgId = optionalText(payload, "orgId");
        if (orgId == null) {
            orgId = current.orgId();
        }
        if (!scope.policy().allowsRecord(
                scope.userId(), scope.deptId(), scope.mergedOrgIds(), current.createBy(), orgId)) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "目标机构超出当前数据范围");
        }
        int sortOrder = parseInt(payload.get("sortOrder"), current.sortOrder());
        boolean enabled = parseBoolean(payload.get("enabled"), current.enabled());
        try {
            int updated = productCategoryMapper.updateByIdAndRevision(
                    rowId, code, name, sortOrder, enabled, orgId, expectedRevision, scope.userId(), clockProvider.now());
            if (updated == 0) {
                throw new BizException("BIZ_REVISION_CONFLICT", "记录已被他人修改，请刷新后重试");
            }
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DATASET_DUPLICATE_KEY", "分类编码已存在");
        }
    }

    @Override
    public void deleteRecord(String datasetId, String rowId, long expectedRevision, DataScopeContext scope) {
        requireProductCategory(datasetId);
        ProductCategoryMapper.Row current = productCategoryMapper.selectById(rowId);
        if (current == null || !scope.policy().allowsRecord(
                scope.userId(), scope.deptId(), scope.mergedOrgIds(), current.createBy(), current.orgId())) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "记录不存在或超出数据范围");
        }
        int deleted = productCategoryMapper.deleteByIdAndRevision(rowId, expectedRevision);
        if (deleted == 0) {
            throw new BizException("BIZ_REVISION_CONFLICT", "记录已被他人修改，请刷新后重试");
        }
    }

    @Override
    public void updateWorkflowState(String datasetId, String rowId, RecordStatus status, Long workflowInstanceId) {
        requireProductCategory(datasetId);
        productCategoryMapper.updateWorkflowState(rowId, status.name(), workflowInstanceId);
    }

    private void requireProductCategory(String datasetId) {
        if (!PRODUCT_CATEGORIES_ID.equals(datasetId)) {
            throw new BizException(ResponseCode.AUTH_FORBIDDEN.code(), "当前数据集不支持写入");
        }
    }

    private String resolveScopeMode(DataScopeContext scope) {
        DataScopePolicy.Kind kind = scope.policy().kind();
        return switch (kind) {
            case ALL -> "ALL";
            case SELF -> (scope.userId() == null || scope.userId().isBlank()) ? "DENY" : "SELF";
            case SELF_ORG -> (scope.deptId() == null || scope.deptId().isBlank()) ? "DENY" : "SELF_ORG";
            case MENU_ORG_SCOPE -> scope.mergedOrgIds().isEmpty() ? "DENY" : "MENU_ORG_SCOPE";
        };
    }

    private Map<String, Object> toMap(ProductCategoryMapper.Row row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", row.id());
        map.put("code", row.code());
        map.put("name", row.name());
        map.put("sortOrder", row.sortOrder());
        map.put("enabled", row.enabled());
        map.put("orgId", row.orgId());
        map.put("workflowStatus", row.workflowStatus());
        map.put("workflowInstanceId", row.workflowInstanceId() == null ? null : String.valueOf(row.workflowInstanceId()));
        map.put("revision", row.revision());
        return map;
    }

    private static String escapeFilter(Map<String, Object> filters, String key) {
        String raw = rawFilter(filters, key);
        return raw == null ? null : SqlLikeUtils.escape(raw);
    }

    private static String rawFilter(Map<String, Object> filters, String key) {
        if (filters == null) {
            return null;
        }
        Object val = filters.get(key);
        if (val == null) {
            return null;
        }
        String text = String.valueOf(val).trim();
        return text.isEmpty() ? null : text;
    }

    private static Map<String, Object> applySessionDefaults(
            DatasetDescriptor descriptor,
            Map<String, Object> rawPayload,
            DataScopeContext scope
    ) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (rawPayload != null) {
            result.putAll(rawPayload);
        }
        for (FieldDescriptor field : descriptor.fields()) {
            if (field.defaultValueExpr() == null || field.defaultValueExpr().isBlank()) {
                continue;
            }
            Object existing = result.get(field.key());
            if (existing == null || String.valueOf(existing).isBlank()) {
                String resolved = DatasetPort.resolveSessionVariable(field.defaultValueExpr(), scope);
                if (resolved != null && !resolved.isBlank()) {
                    result.put(field.key(), resolved);
                }
            }
        }
        return result;
    }

    private static String requireText(Map<String, Object> payload, String key, String message) {
        String val = optionalText(payload, key);
        if (val == null) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), message);
        }
        return val;
    }

    private static String optionalText(Map<String, Object> payload, String key) {
        if (payload == null || payload.get(key) == null) {
            return null;
        }
        String text = String.valueOf(payload.get(key)).trim();
        return text.isEmpty() ? null : text;
    }

    private static int parseInt(Object value, int fallback) {
        if (value instanceof Number num) {
            return num.intValue();
        }
        if (value instanceof String str && !str.isBlank()) {
            try {
                return Integer.parseInt(str.trim());
            } catch (NumberFormatException ex) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "排序号必须为整数");
            }
        }
        return fallback;
    }

    @Override
    public List<DatasetConfigView> listDatasetConfigs() {
        List<DatasetConfigView> result = new ArrayList<>();
        result.add(new DatasetConfigView(
                PRODUCT_CATEGORIES.datasetId(), PRODUCT_CATEGORIES.name(), "TABLE", "biz_product_category", null,
                PRODUCT_CATEGORIES.rowKey(), PRODUCT_CATEGORIES.orgField(), PRODUCT_CATEGORIES.creatorField(),
                PRODUCT_CATEGORIES.capabilities(), PRODUCT_CATEGORIES.fields(), 1L, true
        ));
        result.add(new DatasetConfigView(
                PURCHASE_RECONCILIATION.datasetId(), PURCHASE_RECONCILIATION.name(), "SQL", null, null,
                PURCHASE_RECONCILIATION.rowKey(), PURCHASE_RECONCILIATION.orgField(), PURCHASE_RECONCILIATION.creatorField(),
                PURCHASE_RECONCILIATION.capabilities(), PURCHASE_RECONCILIATION.fields(), 1L, true
        ));
        for (DatasetRow row : datasetMapper.selectAll()) {
            result.add(toConfigView(row));
        }
        return List.copyOf(result);
    }

    @Override
    public Optional<DatasetConfigView> findDatasetConfig(String datasetId) {
        return listDatasetConfigs().stream()
                .filter(item -> item.datasetId().equals(datasetId))
                .findFirst();
    }

    @Override
    public List<TableSummary> listAvailableTables() {
        List<TableSummary> tables = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = conn.getSchema();
            try (ResultSet rs = meta.getTables(catalog, schema, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    if (name == null) {
                        continue;
                    }
                    String lower = name.toLowerCase();
                    if (lower.startsWith("flow_") || lower.startsWith("sys_data_page")
                            || lower.equals("sys_dataset") || lower.startsWith("sys_management_")) {
                        continue;
                    }
                    String remarks = rs.getString("REMARKS");
                    tables.add(new TableSummary(name, remarks == null ? "" : remarks));
                }
            }
        } catch (Exception ex) {
            throw new BizException(ResponseCode.SYS_INTERNAL_ERROR.code(), "读取数据库表列表失败: " + ex.getMessage());
        }
        tables.sort((a, b) -> a.tableName().compareToIgnoreCase(b.tableName()));
        return List.copyOf(tables);
    }

    @Override
    public List<FieldDescriptor> inspectTableColumns(String tableName) {
        if (tableName == null || !SAFE_IDENTIFIER.matcher(tableName.trim()).matches()) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "表名格式无效");
        }
        String cleanTable = tableName.trim();
        List<FieldDescriptor> fields = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = conn.getSchema();
            try (ResultSet rs = meta.getColumns(catalog, schema, cleanTable, "%")) {
                while (rs.next()) {
                    String colName = rs.getString("COLUMN_NAME");
                    if (colName == null) {
                        continue;
                    }
                    String lower = colName.toLowerCase();
                    if (lower.equals("revision") || lower.equals("workflow_status") || lower.equals("workflow_instance_id")
                            || lower.equals("create_time") || lower.equals("update_time")
                            || lower.equals("create_by") || lower.equals("update_by")
                            || lower.equals("create_ip") || lower.equals("update_ip")
                            || lower.equals("password")) {
                        continue;
                    }
                    String key = toCamelCase(lower);
                    String remarks = rs.getString("REMARKS");
                    String label = (remarks != null && !remarks.isBlank()) ? remarks.trim() : colName;
                    String type = mapSqlType(rs.getInt("DATA_TYPE"));
                    boolean isId = lower.equals("id");
                    boolean isOrg = lower.equals("org_id") || lower.equals("dept_id");
                    boolean required = !isId && !isOrg && rs.getInt("NULLABLE") == DatabaseMetaData.columnNoNulls;
                    fields.add(new FieldDescriptor(
                            key,
                            label,
                            type,
                            !isId && !isOrg && "string".equals(type),
                            !isId,
                            !isId,
                            !isId,
                            required,
                            null,
                            isOrg ? DatasetPort.VAR_CURRENT_USER_ORG_ID : null,
                            isOrg
                    ));
                }
            }
        } catch (Exception ex) {
            throw new BizException(ResponseCode.SYS_INTERNAL_ERROR.code(), "读取表字段失败: " + ex.getMessage());
        }
        if (fields.isEmpty()) {
            throw new BizException(ResponseCode.SYS_NOT_FOUND.code(), "未找到数据表或无可配置字段: " + cleanTable);
        }
        return List.copyOf(fields);
    }

    @Override
    @Transactional
    public DatasetConfigView createDataset(DatasetSaveCommand command, String actorId) {
        validateSaveCommand(command);
        if (PRODUCT_CATEGORIES_ID.equals(command.datasetId()) || PURCHASE_RECONCILIATION_ID.equals(command.datasetId())) {
            throw new BizException("BIZ_DATASET_DUPLICATE_KEY", "数据集标识与内置数据集冲突");
        }
        String id = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        boolean isTable = "TABLE".equals(command.sourceType());
        Capabilities caps = isTable ? command.capabilities() : new Capabilities(true, false, false, false);
        try {
            datasetMapper.insert(
                    id, command.datasetId(), command.name(), command.sourceType(),
                    isTable ? command.tableName() : null,
                    isTable ? null : command.sqlText(),
                    command.rowKey(), command.orgField(), command.creatorField(),
                    caps.create(), caps.update(), caps.delete(),
                    writeFieldsJson(command.fields()), actorId, now
            );
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DATASET_DUPLICATE_KEY", "数据集标识已存在: " + command.datasetId());
        }
        return toConfigView(datasetMapper.selectByDatasetId(command.datasetId()));
    }

    @Override
    @Transactional
    public DatasetConfigView updateDataset(DatasetSaveCommand command, long expectedRevision, String actorId) {
        validateSaveCommand(command);
        boolean isTable = "TABLE".equals(command.sourceType());
        Capabilities caps = isTable ? command.capabilities() : new Capabilities(true, false, false, false);
        int updated = datasetMapper.update(
                command.datasetId(), command.name(), command.sourceType(),
                isTable ? command.tableName() : null,
                isTable ? null : command.sqlText(),
                command.rowKey(), command.orgField(), command.creatorField(),
                caps.create(), caps.update(), caps.delete(),
                writeFieldsJson(command.fields()), expectedRevision, actorId, clockProvider.now()
        );
        if (updated == 0) {
            throw new BizException("BIZ_REVISION_CONFLICT", "数据集不存在或已被他人修改，请刷新后重试");
        }
        return toConfigView(datasetMapper.selectByDatasetId(command.datasetId()));
    }

    @Override
    @Transactional
    public boolean deleteDataset(String datasetId) {
        if (PRODUCT_CATEGORIES_ID.equals(datasetId) || PURCHASE_RECONCILIATION_ID.equals(datasetId)) {
            return false;
        }
        return datasetMapper.deleteByDatasetId(datasetId) > 0;
    }

    private PageResult<Map<String, Object>> queryCustomDataset(
            DatasetRow row,
            Map<String, Object> filters,
            PageQuery pageQuery
    ) {
        String baseSql;
        if ("TABLE".equals(row.sourceType())) {
            if (row.tableName() == null || !SAFE_IDENTIFIER.matcher(row.tableName()).matches()) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "数据集表名无效");
            }
            baseSql = "SELECT * FROM " + row.tableName();
        } else {
            validateReadOnlySql(row.sqlText());
            baseSql = row.sqlText();
        }
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM (" + baseSql + ") t", Long.class);
        long total = totalObj == null ? 0L : totalObj;
        if (total == 0L) {
            return PageResult.empty(pageQuery);
        }
        List<Map<String, Object>> rawRows = jdbcTemplate.queryForList(
                "SELECT * FROM (" + baseSql + ") t LIMIT ? OFFSET ?",
                pageQuery.size(),
                Math.toIntExact(pageQuery.offset())
        );
        List<Map<String, Object>> normalized = rawRows.stream().map(raw -> {
            Map<String, Object> item = new LinkedHashMap<>();
            raw.forEach((k, v) -> item.put(toCamelCase(k.toLowerCase()), v));
            return item;
        }).toList();
        return PageResult.of(normalized, total, pageQuery);
    }

    private void validateSaveCommand(DatasetSaveCommand cmd) {
        if (!SAFE_DATASET_ID.matcher(cmd.datasetId()).matches()) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "数据集标识仅支持 2-64 位字母、数字、中划线或下划线");
        }
        if ("TABLE".equals(cmd.sourceType())) {
            if (cmd.tableName() == null || !SAFE_IDENTIFIER.matcher(cmd.tableName()).matches()) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "请选择有效的数据表");
            }
        } else if ("SQL".equals(cmd.sourceType())) {
            validateReadOnlySql(cmd.sqlText());
        } else {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "不支持的数据集来源类型: " + cmd.sourceType());
        }
    }

    private static void validateReadOnlySql(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "SQL 查询语句不能为空");
        }
        String normalized = sql.trim().toLowerCase();
        if (!normalized.startsWith("select ") || normalized.contains(";")) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "仅支持单条 SELECT 只读查询语句");
        }
        for (String forbidden : List.of(" insert ", " update ", " delete ", " drop ", " alter ", " truncate ", " create ")) {
            if (normalized.contains(forbidden)) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "只读 SQL 禁止包含写操作关键字");
            }
        }
    }

    private DatasetDescriptor toDescriptor(DatasetRow row) {
        return new DatasetDescriptor(
                row.datasetId(),
                row.name(),
                "rev-" + row.revision(),
                row.rowKey(),
                row.orgField(),
                row.creatorField(),
                new Capabilities(true, row.allowCreate(), row.allowUpdate(), row.allowDelete()),
                readFieldsJson(row.fieldsJson())
        );
    }

    private DatasetConfigView toConfigView(DatasetRow row) {
        return new DatasetConfigView(
                row.datasetId(),
                row.name(),
                row.sourceType(),
                row.tableName(),
                row.sqlText(),
                row.rowKey(),
                row.orgField(),
                row.creatorField(),
                new Capabilities(true, row.allowCreate(), row.allowUpdate(), row.allowDelete()),
                readFieldsJson(row.fieldsJson()),
                row.revision(),
                false
        );
    }

    private String writeFieldsJson(List<FieldDescriptor> fields) {
        try {
            return objectMapper.writeValueAsString(fields);
        } catch (Exception ex) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "字段配置序列化失败");
        }
    }

    private List<FieldDescriptor> readFieldsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String mapSqlType(int sqlType) {
        return switch (sqlType) {
            case Types.BIT, Types.BOOLEAN -> "boolean";
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT,
                 Types.FLOAT, Types.DOUBLE, Types.REAL, Types.DECIMAL, Types.NUMERIC -> "number";
            case Types.DATE, Types.TIME, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> "date";
            default -> "string";
        };
    }

    private static String toCamelCase(String snake) {
        StringBuilder sb = new StringBuilder();
        boolean upperNext = false;
        for (int i = 0; i < snake.length(); i++) {
            char c = snake.charAt(i);
            if (c == '_') {
                upperNext = true;
            } else if (upperNext) {
                sb.append(Character.toUpperCase(c));
                upperNext = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean parseBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String str && !str.isBlank()) {
            return Boolean.parseBoolean(str.trim());
        }
        return fallback;
    }
}
