package com.valcub.modules.position.commands;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.modules.position.domain.rule.PositionDecider;
import com.valcub.modules.position.repository.PositionRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.UserReadPort;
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
import java.util.List;
import java.util.Set;

/**
 * Vertical slice for creating a position ({@code POST /positions}).
 */
@RestController
public class CreatePosition {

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

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final PositionRepository positionRepository;
    private final OrganizationReadPort organizationReadPort;
    private final MenuReadPort menuReadPort;
    private final UserReadPort userReadPort;
    private final AccessRevisionPort accessRevisionPort;
    private final EventPublisher eventPublisher;

    public CreatePosition(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            PositionRepository positionRepository,
            OrganizationReadPort organizationReadPort,
            MenuReadPort menuReadPort,
            UserReadPort userReadPort,
            AccessRevisionPort accessRevisionPort,
            EventPublisher eventPublisher
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.positionRepository = positionRepository;
        this.organizationReadPort = organizationReadPort;
        this.menuReadPort = menuReadPort;
        this.userReadPort = userReadPort;
        this.accessRevisionPort = accessRevisionPort;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/positions")
    @PreAuthorize("hasAuthority('positions:create')")
    @Transactional
    public ApiResponse<String> handle(
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Instant now = clockProvider.now();
        String id = String.valueOf(idGenerator.nextId());
        List<PositionMember> members = request.members().stream()
                .map(m -> new PositionMember(m.userId(), m.organizationIds()))
                .toList();
        String trimmedCode = request.code().trim();
        String trimmedOrgId = request.organizationId() == null ? "" : request.organizationId().trim();

        boolean codeExists = positionRepository.existsByCode(trimmedCode, null);
        boolean menusExist = menuReadPort.existsAllMenus(PositionDecider.extractMenuIds(request.menuIds()));
        boolean usersExist = userReadPort.existsAllUsers(PositionDecider.extractUserIds(members));
        boolean owningOrgEnabled = !trimmedOrgId.isEmpty() && organizationReadPort.existsEnabled(trimmedOrgId);
        boolean orgsExist = owningOrgEnabled && organizationReadPort.existsAllOrganizations(
                PositionDecider.referencedOrganizations(request.organizationId(), request.organizationIds()));

        return PositionDecider.create(
                        id,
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
                        now
                )
                .fold(
                        outcome -> {
                            String actorId = ActorId.resolve(user);
                            String clientIp = ctx != null && ctx.clientIp() != null ? ctx.clientIp() : "0.0.0.0";
                            try {
                                positionRepository.saveNew(outcome.newState(), actorId, now, clientIp);
                            } catch (DuplicateKeyException e) {
                                return ApiResponse.fail(PositionError.CODE_EXISTS);
                            }
                            accessRevisionPort.bumpRevision();
                            accessRevisionPort.revokeUserSessions(
                                    PositionDecider.extractUserIds(outcome.newState().members()));
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(id);
                        },
                        ApiResponse::fail
                );
    }
}
