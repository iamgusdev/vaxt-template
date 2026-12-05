package com.valcub.modules.menu.queries;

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

    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;

    public ListMenus(AccessRevisionPort accessRevisionPort, MenuRepository menuRepository) {
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
    }

    @PreAuthorize("hasAuthority('menus:query')")
    @GetMapping("/menus")
    public ApiResponse<PageResult<MenuNode>> handle(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        long revision = accessRevisionPort.currentRevision();
        return ApiResponse.ok(menuRepository.search(q, new PageQuery(page, size), revision));
    }
}
