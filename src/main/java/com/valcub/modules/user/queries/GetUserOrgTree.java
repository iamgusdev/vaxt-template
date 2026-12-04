package com.valcub.modules.user.queries;

import com.valcub.shared.domain.TreeNode;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for retrieving the organization navigation tree ({@code GET /system/users/tree}).
 */
@RestController
public class GetUserOrgTree {

    private final OrganizationReadPort organizationReadPort;

    public GetUserOrgTree(OrganizationReadPort organizationReadPort) {
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/system/users/tree")
    public ApiResponse<List<TreeNode<OrganizationSummary>>> handle() {
        List<OrganizationSummary> organizations = organizationReadPort.listByIds(Set.of());
        List<TreeNode<OrganizationSummary>> tree = TreeNode.build(
                organizations,
                OrganizationSummary::id,
                OrganizationSummary::parentId
        );
        return ApiResponse.ok(tree);
    }
}
