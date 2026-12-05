package com.valcub.modules.position.commands;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.rule.PositionDecider;
import com.valcub.modules.position.repository.PositionRepository;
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
 * Vertical slice for deleting a position ({@code POST /positions/{id}/delete}).
 */
@RestController
public class DeletePosition {

    private final ClockProvider clockProvider;
    private final PositionRepository positionRepository;
    private final AccessRevisionPort accessRevisionPort;
    private final EventPublisher eventPublisher;

    public DeletePosition(
            ClockProvider clockProvider,
            PositionRepository positionRepository,
            AccessRevisionPort accessRevisionPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.positionRepository = positionRepository;
        this.accessRevisionPort = accessRevisionPort;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/positions/{id}/delete")
    @PreAuthorize("hasAuthority('positions:delete')")
    @Transactional
    public ApiResponse<Boolean> handle(@PathVariable String id) {
        Optional<PositionDetail> existingOpt = positionRepository.findDetailById(id);
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(PositionError.NOT_FOUND);
        }
        PositionDetail existing = existingOpt.get();
        return PositionDecider.delete(existing.group(), clockProvider.now())
                .fold(
                        outcome -> {
                            if (!positionRepository.deleteById(id)) {
                                return ApiResponse.fail(PositionError.NOT_FOUND);
                            }
                            accessRevisionPort.bumpRevision();
                            accessRevisionPort.revokeUserSessions(PositionDecider.extractUserIds(existing.members()));
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(true);
                        },
                        ApiResponse::fail
                );
    }
}
