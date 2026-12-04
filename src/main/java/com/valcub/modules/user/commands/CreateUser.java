package com.valcub.modules.user.commands;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for creating a system user ({@code POST /system/users}).
 */
@RestController
public class CreateUser {

    public record Request(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 64) String organizationId,
            boolean enabled,
            @Size(max = 20) String mobile,
            @Size(max = 100) String email,
            @NotBlank @Size(max = 72) String password
    ) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final OrganizationReadPort organizationReadPort;
    private final AccessRevisionPort accessRevisionPort;

    public CreateUser(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            PasswordEncoder passwordEncoder,
            UserRepository userRepository,
            OrganizationReadPort organizationReadPort,
            AccessRevisionPort accessRevisionPort
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
        this.organizationReadPort = organizationReadPort;
        this.accessRevisionPort = accessRevisionPort;
    }

    @PostMapping("/system/users")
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
        if (userRepository.existsByUsername(request.username())) {
            return ApiResponse.fail(UserError.USERNAME_DUPLICATE);
        }
        if (request.fullName() == null || request.fullName().isBlank()) {
            return ApiResponse.fail(UserError.FULL_NAME_BLANK);
        }
        if (!organizationReadPort.existsEnabled(request.organizationId())) {
            return ApiResponse.fail(UserError.ORGANIZATION_DISABLED_OR_MISSING);
        }

        String id = String.valueOf(idGenerator.nextId());
        String encodedPassword = passwordEncoder.encode(request.password());
        SysUser created = new SysUser(
                id,
                request.username().trim(),
                encodedPassword,
                request.fullName().trim(),
                request.organizationId(),
                request.enabled(),
                0,
                request.mobile(),
                request.email(),
                String.valueOf(actor.userId()),
                clockProvider.now(),
                ctx.clientIp(),
                null,
                null,
                null
        );
        userRepository.insert(created);
        accessRevisionPort.bumpRevision();
        return ApiResponse.ok(id);
    }
}
