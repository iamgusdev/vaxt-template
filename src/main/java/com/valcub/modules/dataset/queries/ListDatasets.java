package com.valcub.modules.dataset.queries;

import com.valcub.shared.port.DatasetPort;
import com.valcub.shared.port.DatasetPort.DatasetDescriptor;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.ResponseCode;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Dataset catalog query endpoints ({@code GET /datasets} and {@code GET /datasets/detail?datasetId=...}).
 */
@RestController
public class ListDatasets {

    private final DatasetPort datasetPort;

    public ListDatasets(DatasetPort datasetPort) {
        this.datasetPort = datasetPort;
    }

    @GetMapping("/datasets")
    @PreAuthorize("hasAuthority('data-pages:query')")
    public ApiResponse<List<DatasetDescriptor>> list(CurrentUser actor) {
        return ApiResponse.ok(datasetPort.listDatasets(actor.userId(), actor.roles()));
    }

    @GetMapping("/datasets/detail")
    @PreAuthorize("hasAuthority('data-pages:query')")
    public ApiResponse<DatasetDescriptor> detail(
            @RequestParam String datasetId,
            CurrentUser actor
    ) {
        return datasetPort.findDataset(datasetId, actor.userId(), actor.roles())
                .map(ApiResponse::ok)
                .orElseGet(() -> ApiResponse.fail(ResponseCode.SYS_NOT_FOUND, "数据集不存在"));
    }
}
