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

    public record OrganizationTreeItem(
            String id,
            String parentId,
            String name,
            int level,
            boolean enabled,
            long revision
    ) {
        static OrganizationTreeItem from(OrganizationNode node) {
            return new OrganizationTreeItem(
                    node.id(),
                    node.parentId(),
                    node.name(),
                    node.level(),
                    node.enabled(),
                    node.version()
            );
        }
    }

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
    public ApiResponse<List<TreeNode<OrganizationTreeItem>>> handle() {
        long revision = accessRevisionPort.currentRevision();
        List<OrganizationTreeItem> orgs = organizationRepository.findAll(revision).stream()
                .map(OrganizationTreeItem::from)
                .toList();
        return ApiResponse.ok(TreeNode.build(orgs, OrganizationTreeItem::id, OrganizationTreeItem::parentId));
    }
}
