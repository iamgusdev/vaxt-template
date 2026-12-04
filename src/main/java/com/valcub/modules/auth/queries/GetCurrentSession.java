package com.valcub.modules.auth.queries;

import com.valcub.modules.auth.repository.AuthAccountMapper;
import com.valcub.modules.auth.repository.AuthAccountMapper.DbUserRecord;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice returning the authenticated user's session profile, permissions, and navigation menus ({@code GET /auth/me}).
 */
@RestController
public class GetCurrentSession {

    public record OrganizationRef(String id, String name) {
    }

    public record SessionResponse(
            String id,
            String username,
            String fullName,
            OrganizationRef organization,
            List<String> authorities,
            List<MenuSummary> menus
    ) {
    }

    private final AuthAccountMapper authAccountMapper;
    private final MenuReadPort menuReadPort;
    private final OrganizationReadPort organizationReadPort;

    public GetCurrentSession(
            AuthAccountMapper authAccountMapper,
            MenuReadPort menuReadPort,
            OrganizationReadPort organizationReadPort
    ) {
        this.authAccountMapper = authAccountMapper;
        this.menuReadPort = menuReadPort;
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/auth/me")
    public ApiResponse<SessionResponse> handle(CurrentUser user) {
        String userId = String.valueOf(user.userId());
        DbUserRecord dbUser = authAccountMapper.findById(userId);
        if (dbUser == null) {
            dbUser = authAccountMapper.findByUsername(user.username());
        }
        String fullName = dbUser != null ? dbUser.fullName() : user.username();
        String orgId = dbUser != null ? dbUser.deptId() : null;
        String orgName = orgId != null ? organizationReadPort.findNameById(orgId) : null;
        OrganizationRef org = orgId != null ? new OrganizationRef(orgId, orgName == null ? orgId : orgName) : null;

        List<MenuSummary> menus = menuReadPort.listAllMenus();
        List<String> authorities = menus.stream()
                .map(MenuSummary::permission)
                .filter(p -> p != null && !p.isBlank())
                .distinct()
                .toList();
        if (!user.roles().contains("ADMIN")) {
            authorities = menuReadPort.listGrantedPermissionsByUserId(dbUser != null ? dbUser.id() : userId);
        }

        return ApiResponse.ok(new SessionResponse(
                dbUser != null ? dbUser.id() : userId,
                user.username(),
                fullName,
                org,
                authorities,
                menus
        ));
    }
}
