package com.valcub.modules.user.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.DictionaryReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * Vertical slice for updating a system user's profile ({@code POST /users/{id}?revision=...}).
 */
@RestController
public class UpdateUser {

    public record Request(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 64) String organizationId,
            JsonNode gender,
            @Size(max = 20) String mobile,
            @Email @Size(max = 100) String email
    ) {
    }

    private final ClockProvider clockProvider;
    private final UserRepository userRepository;
    private final OrganizationReadPort organizationReadPort;
    private final AccessRevisionPort accessRevisionPort;
    private final DictionaryReadPort dictionaries;

    public UpdateUser(
            ClockProvider clockProvider,
            UserRepository userRepository,
            OrganizationReadPort organizationReadPort,
            AccessRevisionPort accessRevisionPort,
            DictionaryReadPort dictionaries
    ) {
        this.clockProvider = clockProvider;
        this.userRepository = userRepository;
        this.organizationReadPort = organizationReadPort;
        this.accessRevisionPort = accessRevisionPort;
        this.dictionaries = dictionaries;
    }

    @PostMapping("/users/{id}")
    @PreAuthorize("hasAuthority('users:update')")
    @Transactional
    public ApiResponse<String> handle(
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
        if (request.fullName() == null || request.fullName().isBlank()) {
            return ApiResponse.fail(UserError.FULL_NAME_BLANK);
        }
        String organizationId = request.organizationId() == null ? null : request.organizationId().trim();
        if (organizationId == null || !organizationReadPort.existsEnabled(organizationId)) {
            return ApiResponse.fail(UserError.ORGANIZATION_DISABLED_OR_MISSING);
        }
        var gender = UserGender.resolve(request.gender(), current.gender(), dictionaries);
        if (gender.isEmpty()) {
            return ApiResponse.fail(UserError.GENDER_INVALID);
        }
        if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
            return ApiResponse.fail(UserError.REVISION_CONFLICT);
        }

        SysUser updated = new SysUser(
                current.id(),
                current.username(),
                current.passwordHash(),
                request.fullName().trim(),
                organizationId,
                current.enabled(),
                gender.getAsInt(),
                normalizeOptional(request.mobile()),
                normalizeOptional(request.email()),
                current.createBy(),
                current.createTime(),
                current.createIp(),
                actor.userId(),
                clockProvider.now(),
                ctx.clientIp()
        );
        userRepository.updateProfile(updated);
        if (!Objects.equals(current.organizationId(), organizationId)) {
            accessRevisionPort.revokeUserSessions(id);
        }
        return ApiResponse.ok(id);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
