package com.valcub.modules.auth.queries;

import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * Vertical slice returning the authenticated user's profile and resolved client metadata.
 */
@RestController
public class GetProfile {

    public record ProfileResponse(
            long userId,
            String username,
            Set<String> roles,
            String clientIp,
            String traceId
    ) {
    }

    @GetMapping("/api/auth/profile")
    public ApiResponse<ProfileResponse> handle(CurrentUser user, RequestContext ctx) {
        return ApiResponse.ok(new ProfileResponse(
                user.userId(),
                user.username(),
                user.roles(),
                ctx.clientIp(),
                ctx.traceId()
        ));
    }
}
