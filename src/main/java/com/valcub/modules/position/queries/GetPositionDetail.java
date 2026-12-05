package com.valcub.modules.position.queries;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.UserReadPort;
import com.valcub.shared.port.UserReadPort.UserIdentity;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
            List<UserIdentity> memberUsers,
            long revision
    ) {
    }

    private final PositionRepository positionRepository;
    private final AccessRevisionPort accessRevisionPort;

    private final UserReadPort userReadPort;

    public GetPositionDetail(PositionRepository positionRepository, AccessRevisionPort accessRevisionPort,
                             UserReadPort userReadPort) {
        this.positionRepository = positionRepository;
        this.accessRevisionPort = accessRevisionPort;
        this.userReadPort = userReadPort;
    }

    @GetMapping("/positions/{id}")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<Response> handle(@PathVariable String id) {
        return positionRepository.findDetailById(id)
                .map(detail -> ApiResponse.ok(toResponse(detail, accessRevisionPort.currentRevision())))
                .orElseGet(() -> ApiResponse.fail(PositionError.NOT_FOUND));
    }

    private Response toResponse(PositionDetail detail, long revision) {
        var memberIds = detail.members().stream().map(PositionMember::userId).collect(Collectors.toSet());
        return new Response(
                detail.group(),
                detail.menuIds(),
                detail.organizationIds(),
                detail.members(),
                userReadPort.findUserIdentitiesByIds(memberIds),
                revision
        );
    }
}
