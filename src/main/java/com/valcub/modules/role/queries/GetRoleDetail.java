package com.valcub.modules.role.queries;

import com.valcub.modules.role.domain.error.RoleError;
import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.model.RoleGroup;
import com.valcub.modules.role.domain.model.RoleMember;
import com.valcub.modules.role.repository.RoleRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for fetching role details ({@code GET /roles/{id}}).
 */
@RestController
public class GetRoleDetail {

    public record Response(
            RoleGroup group,
            Set<String> menuIds,
            List<RoleMember> members,
            long revision
    ) {
    }

    private final RoleRepository roleRepository;
    private final AccessRevisionPort accessRevisionPort;

    public GetRoleDetail(RoleRepository roleRepository, AccessRevisionPort accessRevisionPort) {
        this.roleRepository = roleRepository;
        this.accessRevisionPort = accessRevisionPort;
    }

    @GetMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('roles:query')")
    public ApiResponse<Response> handle(@PathVariable String id) {
        return roleRepository.findDetailById(id)
                .map(detail -> ApiResponse.ok(toResponse(detail, accessRevisionPort.currentRevision())))
                .orElseGet(() -> ApiResponse.fail(RoleError.NOT_FOUND));
    }

    private static Response toResponse(RoleDetail detail, long revision) {
        return new Response(detail.group(), detail.menuIds(), detail.members(), revision);
    }
}
