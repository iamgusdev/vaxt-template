package com.valcub.modules.position.queries;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for fetching position details ({@code GET /positions/{id}}).
 */
@RestController
public class GetPositionDetail {

    public record Response(
            PositionGroup group,
            Set<String> menuIds,
            Set<String> organizationIds,
            List<PositionMember> members,
            long revision
    ) {
    }

    private final PositionRepository positionRepository;
    private final AccessRevisionPort accessRevisionPort;

    public GetPositionDetail(PositionRepository positionRepository, AccessRevisionPort accessRevisionPort) {
        this.positionRepository = positionRepository;
        this.accessRevisionPort = accessRevisionPort;
    }

    @GetMapping("/positions/{id}")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<Response> handle(@PathVariable String id) {
        return positionRepository.findDetailById(id)
                .map(detail -> ApiResponse.ok(toResponse(detail, accessRevisionPort.currentRevision())))
                .orElseGet(() -> ApiResponse.fail(PositionError.NOT_FOUND));
    }

    private static Response toResponse(PositionDetail detail, long revision) {
        return new Response(
                detail.group(),
                detail.menuIds(),
                detail.organizationIds(),
                detail.members(),
                revision
        );
    }
}
