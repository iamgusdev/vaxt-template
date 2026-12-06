package com.valcub.shared.port;

import com.valcub.shared.domain.DataScopePolicy;
import com.valcub.shared.domain.WorkflowAccessDecider.RecordStatus;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Cross-module read/write SPI for registered business datasets backing data pages.
 */
public interface DatasetPort {

    String VAR_CURRENT_USER_ORG_ID = "#{currentUser.orgId}";
    String VAR_CURRENT_USER_ID = "#{currentUser.userId}";

    record Capabilities(boolean query, boolean create, boolean update, boolean delete) {
    }

    record FieldDescriptor(
            String key,
            String label,
            String type,
            boolean queryable,
            boolean listable,
            boolean creatable,
            boolean updatable,
            boolean required,
            String dictCode,
            String defaultValueExpr,
            boolean hiddenInForm
    ) {
        public FieldDescriptor(
                String key,
                String label,
                String type,
                boolean queryable,
                boolean listable,
                boolean creatable,
                boolean updatable,
                boolean required,
                String dictCode
        ) {
            this(key, label, type, queryable, listable, creatable, updatable, required, dictCode, null, false);
        }
    }

    static String resolveSessionVariable(String expr, DataScopeContext scope) {
        if (expr == null || expr.isBlank() || scope == null) {
            return null;
        }
        return switch (expr.trim()) {
            case VAR_CURRENT_USER_ORG_ID -> scope.deptId();
            case VAR_CURRENT_USER_ID -> scope.userId();
            default -> null;
        };
    }

    record DatasetDescriptor(
            String datasetId,
            String name,
            String revision,
            String rowKey,
            String orgField,
            String creatorField,
            Capabilities capabilities,
            List<FieldDescriptor> fields
    ) {
        public DatasetDescriptor {
            fields = fields == null ? List.of() : List.copyOf(fields);
        }
    }

    record DataScopeContext(
            String userId,
            String deptId,
            Set<String> mergedOrgIds,
            DataScopePolicy policy
    ) {
        public DataScopeContext {
            mergedOrgIds = mergedOrgIds == null ? Set.of() : Set.copyOf(mergedOrgIds);
        }
    }

    record RecordMeta(
            String rowId,
            String orgId,
            String creatorId,
            RecordStatus workflowStatus,
            Long workflowInstanceId,
            long revision
    ) {
    }

    record TableSummary(String tableName, String comment) {
    }

    record DatasetConfigView(
            String datasetId,
            String name,
            String sourceType,
            String tableName,
            String sqlText,
            String rowKey,
            String orgField,
            String creatorField,
            Capabilities capabilities,
            List<FieldDescriptor> fields,
            long revision,
            boolean builtIn
    ) {
    }

    record DatasetSaveCommand(
            String datasetId,
            String name,
            String sourceType,
            String tableName,
            String sqlText,
            String rowKey,
            String orgField,
            String creatorField,
            Capabilities capabilities,
            List<FieldDescriptor> fields
    ) {
    }

    List<DatasetDescriptor> listDatasets(String actorUserId, Set<String> authorities);

    Optional<DatasetDescriptor> findDataset(String datasetId, String actorUserId, Set<String> authorities);

    PageResult<Map<String, Object>> queryRecords(
            String datasetId,
            Map<String, Object> filters,
            PageQuery pageQuery,
            DataScopeContext scope
    );

    Optional<RecordMeta> findRecordMeta(String datasetId, String rowId);

    String createRecord(
            String datasetId,
            Map<String, Object> payload,
            DataScopeContext scope
    );

    void updateRecord(
            String datasetId,
            String rowId,
            long expectedRevision,
            Map<String, Object> payload,
            DataScopeContext scope
    );

    void deleteRecord(
            String datasetId,
            String rowId,
            long expectedRevision,
            DataScopeContext scope
    );

    void updateWorkflowState(
            String datasetId,
            String rowId,
            RecordStatus status,
            Long workflowInstanceId
    );

    List<DatasetConfigView> listDatasetConfigs();

    Optional<DatasetConfigView> findDatasetConfig(String datasetId);

    List<TableSummary> listAvailableTables();

    List<FieldDescriptor> inspectTableColumns(String tableName);

    DatasetConfigView createDataset(DatasetSaveCommand command, String actorId);

    DatasetConfigView updateDataset(DatasetSaveCommand command, long expectedRevision, String actorId);

    boolean deleteDataset(String datasetId);
}
