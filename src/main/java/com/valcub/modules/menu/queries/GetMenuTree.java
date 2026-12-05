package com.valcub.modules.menu.queries;

import com.valcub.modules.menu.domain.model.MenuKind;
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

    public record MenuTreeItem(
            String id,
            String parentId,
            String name,
            MenuKind kind,
            String path,
            String permission,
            int sortOrder,
            boolean visible,
            boolean cacheable,
            boolean openInNewTab,
            String icon,
            long revision
    ) {
        static MenuTreeItem from(MenuNode node) {
            return new MenuTreeItem(
                    node.id(),
                    node.parentId(),
                    node.name(),
                    node.kind(),
                    node.path(),
                    node.permission(),
                    node.sortOrder(),
                    node.visible(),
                    node.cacheable(),
                    node.openInNewTab(),
                    node.icon(),
                    node.version()
            );
        }
    }

    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;

    public GetMenuTree(AccessRevisionPort accessRevisionPort, MenuRepository menuRepository) {
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
    }

    @PreAuthorize("hasAuthority('menus:query')")
    @GetMapping("/menus/tree")
    public ApiResponse<List<TreeNode<MenuTreeItem>>> handle() {
        long revision = accessRevisionPort.currentRevision();
        List<MenuTreeItem> menus = menuRepository.findAll(revision).stream()
                .map(MenuTreeItem::from)
                .toList();
        return ApiResponse.ok(TreeNode.build(menus, MenuTreeItem::id, MenuTreeItem::parentId));
    }
}
