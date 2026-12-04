package com.valcub.modules.menu.commands;

import com.valcub.modules.menu.domain.rule.MenuDecider;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for deleting a leaf menu node ({@code POST /system/menus/{id}/delete}).
 */
@RestController
public class DeleteMenu {

    public record Response(String id, long revision) {
    }

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;
    private final MenuReadPort menuReadPort;
    private final EventPublisher eventPublisher;

    public DeleteMenu(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            MenuRepository menuRepository,
            MenuReadPort menuReadPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
        this.menuReadPort = menuReadPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PostMapping("/system/menus/{id}/delete")
    public ApiResponse<Response> handle(@PathVariable String id) {
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.currentRevision();
        boolean referenced = menuReadPort.isMenuReferenced(id);

        return MenuDecider.delete(id, menuRepository.findAll(currentRevision), referenced, now)
                .fold(
                        event -> {
                            menuRepository.deleteById(id);
                            long nextRevision = accessRevisionPort.bumpRevision();
                            eventPublisher.publishAll(List.of(event));
                            return ApiResponse.ok(new Response(id, nextRevision));
                        },
                        ApiResponse::fail
                );
    }
}
