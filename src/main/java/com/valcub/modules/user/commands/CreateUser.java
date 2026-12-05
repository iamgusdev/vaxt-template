package com.valcub.modules.user.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.DictionaryReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for creating a system user ({@code POST /users}).
 */
@RestController
public class CreateUser {

    public record Request(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 64) String organizationId,
            boolean enabled,
            JsonNode gender,
            @Size(max = 20) String mobile,
            @Email @Size(max = 100) String email,
            @NotBlank @Size(max = 72) String password
    ) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final OrganizationReadPort organizationReadPort;
    private final AccessRevisionPort accessRevisionPort;
    private final DictionaryReadPort dictionaries;

    public CreateUser(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            PasswordEncoder passwordEncoder,
            UserRepository userRepository,
            OrganizationReadPort organizationReadPort,
            AccessRevisionPort accessRevisionPort,
            DictionaryReadPort dictionaries
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
        this.organizationReadPort = organizationReadPort;
        this.accessRevisionPort = accessRevisionPort;
        this.dictionaries = dictionaries;
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('users:create')")
    @Transactional
    public ApiResponse<String> handle(
            @Valid @RequestBody Request request,
            CurrentUser actor,
            RequestContext ctx
    ) {
        if (!SysUser.isValidRawPassword(request.password())) {
            return ApiResponse.fail(UserError.PASSWORD_INVALID);
        }
        if (request.username() == null || request.username().isBlank()) {
            return ApiResponse.fail(UserError.USERNAME_BLANK);
        }
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            return ApiResponse.fail(UserError.USERNAME_DUPLICATE);
        }
        if (request.fullName() == null || request.fullName().isBlank()) {
            return ApiResponse.fail(UserError.FULL_NAME_BLANK);
        }
        String organizationId = request.organizationId() == null ? null : request.organizationId().trim();
        if (organizationId == null || !organizationReadPort.existsEnabled(organizationId)) {
            return ApiResponse.fail(UserError.ORGANIZATION_DISABLED_OR_MISSING);
        }

        var gender = UserGender.resolve(request.gender(), null, dictionaries);
        if (gender.isEmpty()) {
            return ApiResponse.fail(UserError.GENDER_INVALID);
        }
        String id = String.valueOf(idGenerator.nextId());
        String encodedPassword = passwordEncoder.encode(request.password());
        SysUser created = new SysUser(
                id,
                username,
                encodedPassword,
                request.fullName().trim(),
                organizationId,
                request.enabled(),
                gender.getAsInt(),
                normalizeOptional(request.mobile()),
                normalizeOptional(request.email()),
                ActorId.resolve(actor),
                clockProvider.now(),
                ctx.clientIp(),
                null,
                null,
                null
        );
        try {
            userRepository.insert(created);
        } catch (DuplicateKeyException ex) {
            return ApiResponse.fail(UserError.USERNAME_DUPLICATE);
        }
        accessRevisionPort.bumpRevision();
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
