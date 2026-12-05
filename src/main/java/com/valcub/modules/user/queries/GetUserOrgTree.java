package com.valcub.modules.user.queries;

import com.valcub.shared.domain.TreeNode;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice for retrieving the organization navigation tree ({@code GET /users/tree}).
 */
@RestController
public class GetUserOrgTree {

    private final OrganizationReadPort organizationReadPort;

    public GetUserOrgTree(OrganizationReadPort organizationReadPort) {
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/users/tree")
    @PreAuthorize("hasAuthority('users:query')")
    public ApiResponse<List<TreeNode<OrganizationSummary>>> handle() {
        List<OrganizationSummary> organizations = organizationReadPort.listAll();
        List<TreeNode<OrganizationSummary>> tree = TreeNode.build(
                organizations,
                OrganizationSummary::id,
                OrganizationSummary::parentId
        );
        return ApiResponse.ok(tree);
    }
}
