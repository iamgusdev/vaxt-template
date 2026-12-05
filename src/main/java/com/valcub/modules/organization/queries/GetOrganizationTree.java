package com.valcub.modules.organization.queries;

import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.modules.organization.repository.OrganizationRepository;
import com.valcub.shared.domain.TreeNode;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice for retrieving the full organization tree ({@code GET /organizations/tree}).
 */
@RestController
public class GetOrganizationTree {

    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationRepository organizationRepository;

    public GetOrganizationTree(
            AccessRevisionPort accessRevisionPort,
            OrganizationRepository organizationRepository
    ) {
        this.accessRevisionPort = accessRevisionPort;
        this.organizationRepository = organizationRepository;
    }

    @PreAuthorize("hasAuthority('organizations:query')")
    @GetMapping("/organizations/tree")
    public ApiResponse<List<TreeNode<OrganizationNode>>> handle() {
        long revision = accessRevisionPort.currentRevision();
        List<OrganizationNode> orgs = organizationRepository.findAll(revision);
        return ApiResponse.ok(TreeNode.build(orgs, OrganizationNode::id, OrganizationNode::parentId));
    }
}
