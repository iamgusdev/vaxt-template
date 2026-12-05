package com.valcub.modules.role.commands;

import com.valcub.modules.role.domain.error.RoleError;
import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.rule.RoleDecider;
import com.valcub.modules.role.repository.RoleRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Vertical slice for deleting a role ({@code POST /roles/{id}/delete}).
 */
@RestController
public class DeleteRole {

    private final ClockProvider clockProvider;
    private final RoleRepository roleRepository;
    private final AccessRevisionPort accessRevisionPort;
    private final EventPublisher eventPublisher;

    public DeleteRole(
            ClockProvider clockProvider,
            RoleRepository roleRepository,
            AccessRevisionPort accessRevisionPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.roleRepository = roleRepository;
        this.accessRevisionPort = accessRevisionPort;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/roles/{id}/delete")
    @PreAuthorize("hasAuthority('roles:delete')")
    @Transactional
    public ApiResponse<Boolean> handle(@PathVariable String id) {
        Optional<RoleDetail> existingOpt = roleRepository.findDetailById(id);
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(RoleError.NOT_FOUND);
        }
        RoleDetail existing = existingOpt.get();
        return RoleDecider.delete(existing.group(), clockProvider.now())
                .fold(
                        outcome -> {
                            if (!roleRepository.deleteById(id)) {
                                return ApiResponse.fail(RoleError.NOT_FOUND);
                            }
                            accessRevisionPort.bumpRevision();
                            accessRevisionPort.revokeUserSessions(RoleDecider.extractUserIds(existing.members()));
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(true);
                        },
                        ApiResponse::fail
                );
    }
}
