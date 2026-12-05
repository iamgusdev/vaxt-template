package com.valcub.modules.user.queries;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.modules.user.repository.UserRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice for listing system users ({@code GET /users}).
 */
@RestController
public class ListUsers {

    public record UserSummary(
            String id,
            String username,
            String fullName,
            String organizationId,
            boolean enabled,
            int gender,
            String mobile,
            String email,
            long revision
    ) {
    }

    private final UserRepository userRepository;
    private final AccessRevisionPort accessRevisionPort;

    public ListUsers(UserRepository userRepository, AccessRevisionPort accessRevisionPort) {
        this.userRepository = userRepository;
        this.accessRevisionPort = accessRevisionPort;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('users:query')")
    public ApiResponse<PageResult<UserSummary>> handle(
            @RequestParam(required = false) String organizationId,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PageQuery pageQuery = new PageQuery(page, size);
        PageResult<SysUser> result = userRepository.findPage(organizationId, q, pageQuery);
        long revision = accessRevisionPort.currentRevision();
        List<UserSummary> items = result.items().stream()
                .map(u -> new UserSummary(
                        u.id(),
                        u.username(),
                        u.fullName(),
                        u.organizationId(),
                        u.enabled(),
                        u.gender(),
                        u.mobile(),
                        u.email(),
                        revision
                ))
                .toList();
        return ApiResponse.ok(new PageResult<>(items, result.total(), result.page(), result.size()));
    }
}
