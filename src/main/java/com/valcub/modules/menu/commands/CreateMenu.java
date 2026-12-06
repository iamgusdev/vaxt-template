package com.valcub.modules.menu.commands;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.rule.MenuDecider;
import com.valcub.modules.menu.domain.rule.MenuDecider.MenuDraft;
import com.valcub.modules.menu.repository.MenuRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.DataPageMenuBindingPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Vertical slice for creating a menu node ({@code POST /menus}).
 */
@RestController
public class CreateMenu {

    public record Request(
            @NotBlank @Size(max = 64) String parentId,
            @NotBlank @Size(max = 100) String name,
            @NotNull MenuKind kind,
            @Size(max = 255) String path,
            @Size(max = 128) String permission,
            Boolean visible,
            Boolean cacheable,
            Boolean openInNewTab,
            @Size(max = 64) String icon
    ) {
    }

    public record Response(String id, long revision) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;
    private final EventPublisher eventPublisher;

    public CreateMenu(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            MenuRepository menuRepository,
            EventPublisher eventPublisher
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('menus:create')")
    @PostMapping("/menus")
    public ApiResponse<Response> handle(
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        if (request.kind() == MenuKind.PAGE && DataPageMenuBindingPort.isReservedPath(request.path())) {
            return ApiResponse.fail(
                    com.valcub.vaxt.model.ResponseCode.REQ_INVALID_PARAM,
                    "路径 /data-pages/* 为数据页面保留，请通过数据配置页面绑定入口创建"
            );
        }
        String id = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();

        MenuDraft draft = new MenuDraft(
                request.parentId(),
                request.name(),
                request.kind(),
                request.path(),
                request.permission(),
                request.visible(),
                request.cacheable(),
                request.openInNewTab(),
                request.icon()
        );

        return MenuDecider.create(id, menuRepository.findAll(currentRevision), draft, currentRevision + 1L, now)
                .fold(
                        outcome -> {
                            try {
                                menuRepository.insert(
                                        outcome.newState(),
                                        user.userId(),
                                        now,
                                        ctx.clientIp()
                                );
                            } catch (DuplicateKeyException ex) {
                                return ApiResponse.fail(
                                        outcome.newState().kind() == MenuKind.BUTTON
                                                ? MenuError.DUPLICATE_PERMISSION
                                                : MenuError.DUPLICATE_PATH
                                );
                            }
                            long nextRevision = accessRevisionPort.bumpRevision();
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(outcome.newState().id(), nextRevision));
                        },
                        ApiResponse::fail
                );
    }
}
