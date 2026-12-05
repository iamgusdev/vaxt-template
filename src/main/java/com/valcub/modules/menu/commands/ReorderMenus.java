package com.valcub.modules.menu.commands;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.rule.MenuDecider;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for reordering sibling menus under a parent ({@code POST /menus/order?revision=...}).
 */
@RestController
public class ReorderMenus {

    public record Request(
            @NotBlank @Size(max = 64) String parentId,
            @NotEmpty @Size(max = 1000) List<@NotBlank @Size(max = 64) String> ids
    ) {
    }

    public record Response(String parentId, long revision) {
    }

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;
    private final EventPublisher eventPublisher;

    public ReorderMenus(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            MenuRepository menuRepository,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('menus:reorder')")
    @PostMapping("/menus/order")
    public ApiResponse<Response> handle(
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Instant now = clockProvider.now();
        accessRevisionPort.lockRevision();
        List<String> siblings = menuRepository.findChildIds(request.parentId());

        return MenuDecider.reorder(request.parentId(), siblings, request.ids(), now)
                .fold(
                        event -> {
                            if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
                                return ApiResponse.fail(MenuError.REVISION_CONFLICT);
                            }
                            menuRepository.updateSortOrders(
                                    request.ids(),
                                    ActorId.resolve(user),
                                    now,
                                    ctx.clientIp()
                            );
                            eventPublisher.publishAll(List.of(event));
                            return ApiResponse.ok(new Response(request.parentId(), revision + 1L));
                        },
                        ApiResponse::fail
                );
    }
}
