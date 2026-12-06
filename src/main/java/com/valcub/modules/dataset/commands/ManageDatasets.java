package com.valcub.modules.dataset.commands;

import com.valcub.shared.port.DatasetPort;
import com.valcub.shared.port.DatasetPort.Capabilities;
import com.valcub.shared.port.DatasetPort.DatasetConfigView;
import com.valcub.shared.port.DatasetPort.DatasetSaveCommand;
import com.valcub.shared.port.DatasetPort.FieldDescriptor;
import com.valcub.shared.port.DatasetPort.TableSummary;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.ResponseCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Dataset configuration endpoints (table introspection + CRUD).
 * Strictly {@code GET} / {@code POST} with zero path parameters.
 */
@RestController
public class ManageDatasets {

    public record SaveDatasetRequest(
            @NotBlank @Size(max = 64) String datasetId,
            @NotBlank @Size(max = 100) String name,
            @NotBlank String sourceType,
            String tableName,
            String sqlText,
            String rowKey,
            String orgField,
            String creatorField,
            Capabilities capabilities,
            @NotEmpty List<FieldDescriptor> fields,
            Long revision
    ) {
    }

    public record DeleteDatasetRequest(@NotBlank String datasetId) {
    }

    private final DatasetPort datasetPort;

    public ManageDatasets(DatasetPort datasetPort) {
        this.datasetPort = datasetPort;
    }

    @GetMapping("/datasets/manage")
    @PreAuthorize("hasAuthority('datasets:query')")
    public ApiResponse<List<DatasetConfigView>> listAll() {
        return ApiResponse.ok(datasetPort.listDatasetConfigs());
    }

    @GetMapping("/datasets/tables")
    @PreAuthorize("hasAnyAuthority('datasets:create', 'datasets:update')")
    public ApiResponse<List<TableSummary>> listTables() {
        return ApiResponse.ok(datasetPort.listAvailableTables());
    }

    @GetMapping("/datasets/table-columns")
    @PreAuthorize("hasAnyAuthority('datasets:create', 'datasets:update')")
    public ApiResponse<List<FieldDescriptor>> tableColumns(@RequestParam String tableName) {
        return ApiResponse.ok(datasetPort.inspectTableColumns(tableName));
    }

    @PostMapping("/datasets/create")
    @PreAuthorize("hasAuthority('datasets:create')")
    public ApiResponse<DatasetConfigView> create(
            @Valid @RequestBody SaveDatasetRequest req,
            CurrentUser actor
    ) {
        DatasetSaveCommand cmd = toCommand(req);
        return ApiResponse.ok(datasetPort.createDataset(cmd, actor.userId()));
    }

    @PostMapping("/datasets/update")
    @PreAuthorize("hasAuthority('datasets:update')")
    public ApiResponse<DatasetConfigView> update(
            @Valid @RequestBody SaveDatasetRequest req,
            CurrentUser actor
    ) {
        if (req.revision() == null || req.revision() <= 0) {
            return ApiResponse.fail(ResponseCode.REQ_INVALID_PARAM, "缺少数据集版本号");
        }
        return ApiResponse.ok(datasetPort.updateDataset(toCommand(req), req.revision(), actor.userId()));
    }

    @PostMapping("/datasets/delete")
    @PreAuthorize("hasAuthority('datasets:delete')")
    public ApiResponse<Boolean> delete(@Valid @RequestBody DeleteDatasetRequest req) {
        boolean deleted = datasetPort.deleteDataset(req.datasetId());
        if (!deleted) {
            return ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据集不存在或为内置数据集不可删除");
        }
        return ApiResponse.ok(true);
    }

    private static DatasetSaveCommand toCommand(SaveDatasetRequest req) {
        Capabilities caps = req.capabilities() != null
                ? req.capabilities()
                : new Capabilities(true, false, false, false);
        return new DatasetSaveCommand(
                req.datasetId().trim(),
                req.name().trim(),
                req.sourceType().trim().toUpperCase(),
                req.tableName() == null ? null : req.tableName().trim(),
                req.sqlText() == null ? null : req.sqlText().trim(),
                req.rowKey() == null ? null : req.rowKey().trim(),
                req.orgField() == null ? null : req.orgField().trim(),
                req.creatorField() == null ? null : req.creatorField().trim(),
                caps,
                req.fields()
        );
    }
}
