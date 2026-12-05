package com.valcub.modules.user.commands;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.domain.UserError;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for changing a system user's password ({@code POST /users/{id}/password}).
 */
@RestController
public class ChangeUserPassword {

    public record Request(
            @NotBlank @Size(max = 72) String password,
            @NotBlank @Size(max = 72) String confirmPassword
    ) {
    }

    private final ClockProvider clockProvider;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final AccessRevisionPort accessRevisionPort;

    public ChangeUserPassword(
            ClockProvider clockProvider,
            PasswordEncoder passwordEncoder,
            UserRepository userRepository,
            AccessRevisionPort accessRevisionPort
    ) {
        this.clockProvider = clockProvider;
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
        this.accessRevisionPort = accessRevisionPort;
    }

    @PostMapping("/users/{id}/password")
    @PreAuthorize("hasAuthority('users:update')")
    @Transactional
    public ApiResponse<Boolean> handle(
            @PathVariable String id,
            @Valid @RequestBody Request request,
            CurrentUser actor,
            RequestContext ctx
    ) {
        if (!request.password().equals(request.confirmPassword())) {
            return ApiResponse.fail(UserError.PASSWORD_MISMATCH);
        }
        if (!SysUser.isValidRawPassword(request.password())) {
            return ApiResponse.fail(UserError.PASSWORD_INVALID);
        }

        SysUser current = userRepository.findById(id).orElse(null);
        if (current == null) {
            return ApiResponse.fail(UserError.NOT_FOUND);
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        SysUser updated = new SysUser(
                current.id(),
                current.username(),
                encodedPassword,
                current.fullName(),
                current.organizationId(),
                current.enabled(),
                current.gender(),
                current.mobile(),
                current.email(),
                current.createBy(),
                current.createTime(),
                current.createIp(),
                ActorId.resolve(actor),
                clockProvider.now(),
                ctx.clientIp()
        );
        userRepository.updatePassword(updated);
        accessRevisionPort.revokeUserSessions(id);
        accessRevisionPort.bumpRevision();
        return ApiResponse.ok(true);
    }
}
