package com.valcub.modules.role.queries;

import com.valcub.modules.role.domain.model.RoleGroup;
import com.valcub.modules.role.repository.RoleRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for listing roles ({@code GET /roles?q=&page=&size=}).
 */
@RestController
public class ListRoles {

    private final RoleRepository roleRepository;

    public ListRoles(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('roles:query')")
    public ApiResponse<PageResult<RoleGroup>> handle(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(roleRepository.findPage(q, new PageQuery(page, size)));
    }
}
