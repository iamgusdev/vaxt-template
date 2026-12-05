package com.valcub.modules.user.commands;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.events.UserDeletedIntegrationEvent;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice for deleting a system user ({@code POST /users/{id}/delete}).
 */
@RestController
public class DeleteUser {

    private final UserRepository userRepository;
    private final AccessRevisionPort accessRevisionPort;
    private final ClockProvider clockProvider;
    private final EventPublisher eventPublisher;

    public DeleteUser(
            UserRepository userRepository,
            AccessRevisionPort accessRevisionPort,
            ClockProvider clockProvider,
            EventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.accessRevisionPort = accessRevisionPort;
        this.clockProvider = clockProvider;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/users/{id}/delete")
    @PreAuthorize("hasAuthority('users:delete')")
    @Transactional
    public ApiResponse<Boolean> handle(
            @PathVariable String id,
            CurrentUser actor
    ) {
        SysUser current = userRepository.findById(id).orElse(null);
        if (current == null) {
            return ApiResponse.fail(UserError.NOT_FOUND);
        }
        if (current.id().equals(ActorId.resolve(actor))) {
            return ApiResponse.fail(UserError.SELF_PROTECTION);
        }
        if (!userRepository.deleteById(id)) {
            return ApiResponse.fail(UserError.NOT_FOUND);
        }
        accessRevisionPort.deleteUserSessionVersion(id);
        accessRevisionPort.bumpRevision();
        eventPublisher.publishAll(List.of(new UserDeletedIntegrationEvent(id, clockProvider.now())));
        return ApiResponse.ok(true);
    }
}
