package com.valcub.modules.position.queries;

import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for listing positions ({@code GET /positions?q=&organizationId=&page=&size=}).
 */
@RestController
public class ListPositions {

    private final PositionRepository positionRepository;

    public ListPositions(PositionRepository positionRepository) {
        this.positionRepository = positionRepository;
    }

    @GetMapping("/positions")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<PageResult<PositionGroup>> handle(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String organizationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(positionRepository.findPage(q, organizationId, new PageQuery(page, size)));
    }
}
