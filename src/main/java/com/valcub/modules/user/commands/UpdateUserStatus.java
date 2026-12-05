package com.valcub.modules.user.commands;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for toggling a system user's enabled status ({@code POST /users/{id}/status?revision=...}).
 */
@RestController
public class UpdateUserStatus {

    public record Request(@NotNull Boolean enabled) {
    }

    private final ClockProvider clockProvider;
    private final UserRepository userRepository;
    private final OrganizationReadPort organizationReadPort;
    private final AccessRevisionPort accessRevisionPort;

    public UpdateUserStatus(
            ClockProvider clockProvider,
            UserRepository userRepository,
            OrganizationReadPort organizationReadPort,
            AccessRevisionPort accessRevisionPort
    ) {
        this.clockProvider = clockProvider;
        this.userRepository = userRepository;
        this.organizationReadPort = organizationReadPort;
        this.accessRevisionPort = accessRevisionPort;
    }

    @PostMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('users:update')")
    @Transactional
    public ApiResponse<Boolean> handle(
            @PathVariable String id,
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser actor,
            RequestContext ctx
    ) {
        SysUser current = userRepository.findById(id).orElse(null);
        if (current == null) {
            return ApiResponse.fail(UserError.NOT_FOUND);
        }
        String actorId = ActorId.resolve(actor);
        if (!request.enabled() && current.id().equals(actorId)) {
            return ApiResponse.fail(UserError.SELF_PROTECTION);
        }
        if (request.enabled() && !organizationReadPort.existsEnabled(current.organizationId())) {
            return ApiResponse.fail(UserError.ORGANIZATION_DISABLED_OR_MISSING);
        }
        if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
            return ApiResponse.fail(UserError.REVISION_CONFLICT);
        }

        SysUser updated = new SysUser(
                current.id(),
                current.username(),
                current.passwordHash(),
                current.fullName(),
                current.organizationId(),
                request.enabled(),
                current.gender(),
                current.mobile(),
                current.email(),
                current.createBy(),
                current.createTime(),
                current.createIp(),
                actorId,
                clockProvider.now(),
                ctx.clientIp()
        );
        userRepository.updateStatus(updated);
        if (current.enabled() && !request.enabled()) {
            accessRevisionPort.revokeUserSessions(id);
        }
        return ApiResponse.ok(true);
    }
}
