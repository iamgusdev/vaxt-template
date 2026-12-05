package com.valcub.modules.menu.queries;

import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for paginated menu search ({@code GET /menus}).
 */
@RestController
public class ListMenus {

    public record MenuItem(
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
        static MenuItem from(MenuNode node) {
            return new MenuItem(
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

    public ListMenus(AccessRevisionPort accessRevisionPort, MenuRepository menuRepository) {
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
    }

    @PreAuthorize("hasAuthority('menus:query')")
    @GetMapping("/menus")
    public ApiResponse<PageResult<MenuItem>> handle(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        long revision = accessRevisionPort.currentRevision();
        return ApiResponse.ok(
                menuRepository.search(q, new PageQuery(page, size), revision)
                        .map(MenuItem::from)
        );
    }
}
