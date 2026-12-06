package com.valcub.modules.menu.commands;

import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.modules.menu.domain.rule.MenuDecider;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.DataPageMenuBindingPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for deleting a leaf menu node ({@code POST /menus/{id}/delete}).
 */
@RestController
public class DeleteMenu {

    public record Response(String id, long revision) {
    }

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;
    private final MenuReadPort menuReadPort;
    private final DataPageMenuBindingPort dataPageMenuBindingPort;
    private final EventPublisher eventPublisher;

    public DeleteMenu(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            MenuRepository menuRepository,
            MenuReadPort menuReadPort,
            DataPageMenuBindingPort dataPageMenuBindingPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
        this.menuReadPort = menuReadPort;
        this.dataPageMenuBindingPort = dataPageMenuBindingPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('menus:delete')")
    @PostMapping("/menus/{id}/delete")
    public ApiResponse<Response> handle(@PathVariable String id) {
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();
        if (dataPageMenuBindingPort.findActiveByMenuId(id).isPresent()) {
            return ApiResponse.fail("BIZ_MENU_BOUND_TO_DATA_PAGE", "请先解除页面绑定后再删除菜单");
        }
        boolean referenced = menuReadPort.isMenuReferenced(id);
        List<MenuNode> existing = menuRepository.findAll(currentRevision);
        String previousPermission = existing.stream()
                .filter(m -> m.id().equals(id))
                .findFirst()
                .map(MenuNode::permission)
                .orElse(null);

        return MenuDecider.delete(id, existing, referenced, now)
                .fold(
                        event -> {
                            menuRepository.deleteById(id, previousPermission);
                            long nextRevision = accessRevisionPort.bumpRevision();
                            eventPublisher.publishAll(List.of(event));
                            return ApiResponse.ok(new Response(id, nextRevision));
                        },
                        ApiResponse::fail
                );
    }
}
