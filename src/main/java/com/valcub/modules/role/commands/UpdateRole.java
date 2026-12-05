package com.valcub.modules.role.commands;

import com.valcub.modules.role.domain.error.RoleError;
import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.model.RoleMember;
import com.valcub.modules.role.domain.rule.RoleDecider;
import com.valcub.modules.role.repository.RoleRepository;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Vertical slice for updating a role ({@code POST /roles/{id}?revision=...}).
 */
@RestController
public class UpdateRole {

    public record MemberReq(
            @NotBlank @Size(max = 64) String userId,
            @Size(max = 1000) Set<@NotBlank @Size(max = 64) String> organizationIds
    ) {
    }

    public record Request(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 100) String name,
            @NotNull @Size(max = 1000) Set<@NotBlank @Size(max = 64) String> menuIds,
            @NotNull @Size(max = 1000) List<@NotNull @Valid MemberReq> members
    ) {
    }

    private final ClockProvider clockProvider;
    private final RoleRepository roleRepository;
    private final OrganizationReadPort organizationReadPort;
    private final MenuReadPort menuReadPort;
    private final UserReadPort userReadPort;
    private final AccessRevisionPort accessRevisionPort;
    private final EventPublisher eventPublisher;

    public UpdateRole(
            ClockProvider clockProvider,
            RoleRepository roleRepository,
            OrganizationReadPort organizationReadPort,
            MenuReadPort menuReadPort,
            UserReadPort userReadPort,
            AccessRevisionPort accessRevisionPort,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.roleRepository = roleRepository;
        this.organizationReadPort = organizationReadPort;
        this.menuReadPort = menuReadPort;
        this.userReadPort = userReadPort;
        this.accessRevisionPort = accessRevisionPort;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('roles:update')")
    @Transactional
    public ApiResponse<String> handle(
            @PathVariable String id,
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Optional<RoleDetail> existingOpt = roleRepository.findDetailById(id);
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(RoleError.NOT_FOUND);
        }

        Instant now = clockProvider.now();
        RoleDetail current = existingOpt.get();
        List<RoleMember> members = request.members().stream()
                .map(m -> new RoleMember(m.userId(), m.organizationIds()))
                .toList();
        String trimmedCode = request.code().trim();

        boolean codeExists = roleRepository.existsByCode(trimmedCode, id);
        boolean menusExist = menuReadPort.existsAllMenus(RoleDecider.extractMenuIds(request.menuIds()));
        boolean usersExist = userReadPort.existsAllUsers(RoleDecider.extractUserIds(members));
        boolean orgsExist = organizationReadPort.existsAllOrganizations(RoleDecider.extractOrganizationIds(members));

        return RoleDecider.update(
                        current,
                        request.code(),
                        request.name(),
                        request.menuIds(),
                        members,
                        codeExists,
                        menusExist,
                        usersExist,
                        orgsExist,
                        now
                )
                .fold(
                        outcome -> {
                            if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
                                return ApiResponse.fail(RoleError.REVISION_CONFLICT);
                            }
                            String actorId = ActorId.resolve(user);
                            String clientIp = ctx != null && ctx.clientIp() != null ? ctx.clientIp() : "0.0.0.0";
                            try {
                                if (!roleRepository.saveUpdate(outcome.newState(), actorId, now, clientIp)) {
                                    return ApiResponse.fail(RoleError.NOT_FOUND);
                                }
                            } catch (DuplicateKeyException e) {
                                return ApiResponse.fail(RoleError.CODE_EXISTS);
                            }

                            Set<String> affectedUsers = new HashSet<>(RoleDecider.extractUserIds(current.members()));
                            affectedUsers.addAll(RoleDecider.extractUserIds(outcome.newState().members()));
                            accessRevisionPort.revokeUserSessions(affectedUsers);

                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(id);
                        },
                        ApiResponse::fail
                );
    }
}
