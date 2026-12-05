package com.valcub.modules.menu.queries;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for listing menu options for a given action ({@code GET /menus/options/menus/{action}}).
 */
@RestController
public class ListMenuOptions {

    private static final Set<String> VALID_ACTIONS = Set.of("query", "create", "update");

    public record MenuOption(String id, String parentId, String name, MenuKind kind) {
    }

    private final MenuRepository menuRepository;

    public ListMenuOptions(MenuRepository menuRepository) {
        this.menuRepository = menuRepository;
    }

    @PreAuthorize("hasAuthority('menus:query') or hasAuthority('menus:create') or hasAuthority('menus:update')")
    @GetMapping("/menus/options/menus/{action}")
    public ApiResponse<List<MenuOption>> handle(@PathVariable String action) {
        if (!VALID_ACTIONS.contains(action)) {
            return ApiResponse.fail(MenuError.INVALID_ACTION);
        }
        List<MenuOption> options = menuRepository.findAll(0L).stream()
                .filter(menu -> "query".equals(action) || menu.kind() != MenuKind.BUTTON)
                .map(menu -> new MenuOption(menu.id(), menu.parentId(), menu.name(), menu.kind()))
                .toList();
        return ApiResponse.ok(options);
    }
}
