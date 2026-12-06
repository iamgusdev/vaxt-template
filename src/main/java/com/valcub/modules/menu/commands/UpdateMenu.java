package com.valcub.modules.menu.commands;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.model.MenuNode;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for updating a menu node ({@code POST /menus/{id}?revision=...}).
 */
@RestController
public class UpdateMenu {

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

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final MenuRepository menuRepository;
    private final DataPageMenuBindingPort dataPageMenuBindingPort;
    private final EventPublisher eventPublisher;

    public UpdateMenu(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            MenuRepository menuRepository,
            DataPageMenuBindingPort dataPageMenuBindingPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.menuRepository = menuRepository;
        this.dataPageMenuBindingPort = dataPageMenuBindingPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('menus:update')")
    @PostMapping("/menus/{id}")
    public ApiResponse<Response> handle(
            @PathVariable String id,
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();
        var activeBinding = dataPageMenuBindingPort.findActiveByMenuId(id);
        if (activeBinding.isPresent()) {
            if (request.kind() != MenuKind.PAGE || !activeBinding.get().menuPath().equals(request.path())) {
                return ApiResponse.fail("BIZ_MENU_BOUND_TO_DATA_PAGE", "请先解除页面绑定后再修改路径或类型");
            }
        } else if (DataPageMenuBindingPort.isReservedPath(request.path())) {
            return ApiResponse.fail("BIZ_MENU_PATH_RESERVED", "路径前缀 /data-pages/ 为数据配置页面保留");
        }
        List<MenuNode> existing = menuRepository.findAll(currentRevision);
        String previousPermission = existing.stream()
                .filter(m -> m.id().equals(id))
                .findFirst()
                .map(MenuNode::permission)
                .orElse(null);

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

        return MenuDecider.update(id, existing, draft, revision + 1L, now)
                .fold(
                        outcome -> {
                            if (currentRevision != revision) {
                                return ApiResponse.fail(MenuError.REVISION_CONFLICT);
                            }
                            try {
                                menuRepository.update(
                                        outcome.newState(),
                                        previousPermission,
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
                            if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
                                return ApiResponse.fail(MenuError.REVISION_CONFLICT);
                            }
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(outcome.newState().id(), revision + 1L));
                        },
                        ApiResponse::fail
                );
    }
}
