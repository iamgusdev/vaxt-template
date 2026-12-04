package com.valcub.modules.position.commands;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.modules.position.domain.rule.PositionDecider;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.UserReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Vertical slice for updating a position ({@code POST /system/positions/{id}?revision=...}).
 */
@RestController
public class UpdatePosition {

    public record MemberReq(
            @NotBlank @Size(max = 64) String userId,
            @Size(max = 1000) Set<@NotBlank @Size(max = 64) String> organizationIds
    ) {
    }

    public record Request(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 100) String name,
            @Size(max = 64) String organizationId,
            @NotNull @Size(max = 1000) Set<@NotBlank @Size(max = 64) String> menuIds,
            @Size(max = 1000) Set<@NotBlank @Size(max = 64) String> organizationIds,
            @NotNull @Size(max = 1000) List<@NotNull @Valid MemberReq> members
    ) {
    }

    private final ClockProvider clockProvider;
    private final PositionRepository positionRepository;
    private final OrganizationReadPort organizationReadPort;
    private final MenuReadPort menuReadPort;
    private final UserReadPort userReadPort;
    private final AccessRevisionPort accessRevisionPort;
    private final EventPublisher eventPublisher;

    public UpdatePosition(
            ClockProvider clockProvider,
            PositionRepository positionRepository,
            OrganizationReadPort organizationReadPort,
            MenuReadPort menuReadPort,
            UserReadPort userReadPort,
            AccessRevisionPort accessRevisionPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.positionRepository = positionRepository;
        this.organizationReadPort = organizationReadPort;
        this.menuReadPort = menuReadPort;
        this.userReadPort = userReadPort;
        this.accessRevisionPort = accessRevisionPort;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/system/positions/{id}")
    @Transactional
    public ApiResponse<String> handle(
            @PathVariable String id,
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Optional<PositionDetail> existingOpt = positionRepository.findDetailById(id);
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(PositionError.NOT_FOUND);
        }

        PositionDetail current = existingOpt.get();
        List<PositionMember> members = request.members().stream()
                .map(m -> new PositionMember(m.userId(), m.organizationIds()))
                .toList();
        String trimmedCode = request.code().trim();

        boolean codeExists = positionRepository.existsByCode(trimmedCode, id);
        boolean menusExist = menuReadPort.existsAllMenus(request.menuIds());
        boolean usersExist = userReadPort.existsAllUsers(PositionDecider.extractUserIds(members));
        boolean orgsExist = organizationReadPort.existsAllOrganizations(
                PositionDecider.referencedOrganizations(request.organizationId(), request.organizationIds()));

        return PositionDecider.update(
                        current,
                        request.code(),
                        request.name(),
                        request.organizationId(),
                        request.menuIds(),
                        request.organizationIds(),
                        members,
                        codeExists,
                        menusExist,
                        usersExist,
                        orgsExist,
                        clockProvider.now()
                )
                .fold(
                        outcome -> {
                            if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
                                return ApiResponse.fail(PositionError.REVISION_CONFLICT);
                            }
                            String actorId = String.valueOf(user.userId());
                            String clientIp = ctx != null && ctx.clientIp() != null ? ctx.clientIp() : "0.0.0.0";
                            positionRepository.saveUpdate(outcome.newState(), actorId, clientIp);

                            Set<String> affectedUsers = new HashSet<>(PositionDecider.extractUserIds(current.members()));
                            affectedUsers.addAll(PositionDecider.extractUserIds(outcome.newState().members()));
                            affectedUsers.forEach(accessRevisionPort::revokeUserSessions);

                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(id);
                        },
                        ApiResponse::fail
                );
    }
}
