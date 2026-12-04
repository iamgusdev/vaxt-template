package com.valcub.modules.menu.queries;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for listing menu options for a given action ({@code GET /system/menus/options/menus/{action}}).
 */
@RestController
public class ListMenuOptions {

    private static final Set<String> VALID_ACTIONS = Set.of("query", "create", "update");

    public record MenuOption(String id, String parentId, String name, MenuKind kind) {
    }

    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;

    public ListMenuOptions(AccessRevisionPort accessRevisionPort, MenuRepository menuRepository) {
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
    }

    @GetMapping("/system/menus/options/menus/{action}")
    public ApiResponse<List<MenuOption>> handle(@PathVariable String action) {
        if (!VALID_ACTIONS.contains(action)) {
            return ApiResponse.fail(MenuError.INVALID_ACTION);
        }
        long revision = accessRevisionPort.currentRevision();
        List<MenuOption> options = menuRepository.findAll(revision).stream()
                .filter(menu -> "query".equals(action) || menu.kind() != MenuKind.BUTTON)
                .map(menu -> new MenuOption(menu.id(), menu.parentId(), menu.name(), menu.kind()))
                .toList();
        return ApiResponse.ok(options);
    }
}
