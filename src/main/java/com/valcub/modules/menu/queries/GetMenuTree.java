package com.valcub.modules.menu.queries;

import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.domain.TreeNode;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice for retrieving the full menu tree ({@code GET /menus/tree}).
 */
@RestController
public class GetMenuTree {

    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;

    public GetMenuTree(AccessRevisionPort accessRevisionPort, MenuRepository menuRepository) {
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
    }

    @PreAuthorize("hasAuthority('menus:query')")
    @GetMapping("/menus/tree")
    public ApiResponse<List<TreeNode<MenuNode>>> handle() {
        long revision = accessRevisionPort.currentRevision();
        List<MenuNode> menus = menuRepository.findAll(revision);
        return ApiResponse.ok(TreeNode.build(menus, MenuNode::id, MenuNode::parentId));
    }
}
