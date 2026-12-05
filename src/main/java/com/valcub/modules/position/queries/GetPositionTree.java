package com.valcub.modules.position.queries;

import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionTreeItem;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.shared.domain.TreeNode;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Vertical slice for fetching the organization-position tree ({@code GET /positions/tree}).
 */
@RestController
public class GetPositionTree {

    private final OrganizationReadPort organizationReadPort;
    private final PositionRepository positionRepository;

    public GetPositionTree(OrganizationReadPort organizationReadPort, PositionRepository positionRepository) {
        this.organizationReadPort = organizationReadPort;
        this.positionRepository = positionRepository;
    }

    @GetMapping("/positions/tree")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<List<TreeNode<PositionTreeItem>>> handle() {
        List<OrganizationSummary> organizations = organizationReadPort.listAll();
        Map<String, List<PositionGroup>> positionsByOrg = positionRepository.findAll().stream()
                .filter(p -> p.organizationId() != null)
                .collect(Collectors.groupingBy(PositionGroup::organizationId));

        List<TreeNode<OrganizationSummary>> orgTree = TreeNode.build(
                organizations,
                OrganizationSummary::id,
                OrganizationSummary::parentId
        );
        List<TreeNode<PositionTreeItem>> result = orgTree.stream()
                .map(node -> toPositionTreeNode(node, positionsByOrg))
                .toList();
        return ApiResponse.ok(result);
    }

    private static TreeNode<PositionTreeItem> toPositionTreeNode(
            TreeNode<OrganizationSummary> node,
            Map<String, List<PositionGroup>> positionsByOrg
    ) {
        OrganizationSummary org = node.item();
        Stream<TreeNode<PositionTreeItem>> positionNodes = positionsByOrg.getOrDefault(org.id(), List.of()).stream()
                .map(pos -> new TreeNode<>(new PositionTreeItem(pos.id(), pos.name(), true), List.of()));
        Stream<TreeNode<PositionTreeItem>> childOrgNodes = node.children().stream()
                .map(child -> toPositionTreeNode(child, positionsByOrg));
        return new TreeNode<>(
                new PositionTreeItem(org.id(), org.name(), false),
                Stream.concat(positionNodes, childOrgNodes).toList()
        );
    }
}
