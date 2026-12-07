package com.valcub.modules.auth.queries;

import com.valcub.modules.auth.repository.AuthAccountMapper;
import com.valcub.modules.auth.repository.AuthAccountMapper.DbUserRecord;
import com.valcub.shared.domain.DirectoryTree;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.PermissionDataScopePort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private final PermissionDataScopePort permissionDataScopePort;

    public GetCurrentSession(
            AuthAccountMapper authAccountMapper,
            MenuReadPort menuReadPort,
            OrganizationReadPort organizationReadPort,
            PermissionDataScopePort permissionDataScopePort
    ) {
        this.authAccountMapper = authAccountMapper;
        this.menuReadPort = menuReadPort;
        this.organizationReadPort = organizationReadPort;
        this.permissionDataScopePort = permissionDataScopePort;
    }

    @GetMapping("/auth/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<SessionResponse> handle(CurrentUser user) {
        if (user == null) {
            throw new CredentialsExpiredException("Account is unavailable");
        }
        String userId = user.userId();
        DbUserRecord dbUser = authAccountMapper.findById(userId);
        if (dbUser == null || !dbUser.enabled()) {
            throw new CredentialsExpiredException("Account is unavailable");
        }
        String fullName = dbUser.fullName() != null ? dbUser.fullName() : dbUser.username();
        String orgId = dbUser.deptId();
        String orgName = orgId != null ? organizationReadPort.findNameById(orgId) : null;
        OrganizationRef org = orgId != null ? new OrganizationRef(orgId, orgName == null ? orgId : orgName) : null;

        List<MenuSummary> allMenus = menuReadPort.listAllMenus();
        Set<String> grantedIds = new HashSet<>(menuReadPort.listGrantedMenuIdsByUserId(dbUser.id()));
        List<MenuSummary> menus = filterMenusWithAncestors(allMenus, grantedIds);
        List<String> authorities = allMenus.stream()
                .filter(menu -> grantedIds.contains(menu.id()))
                .map(MenuSummary::permission)
                .filter(perm -> perm != null && !perm.isBlank())
                .distinct()
                .sorted()
                .toList();

        permissionDataScopePort.resolveAllOrgIds();

        return ApiResponse.ok(new SessionResponse(
                dbUser.id(),
                dbUser.username(),
                fullName,
                org,
                authorities,
                menus
        ));
    }

    private static List<MenuSummary> filterMenusWithAncestors(List<MenuSummary> allMenus, Set<String> grantedIds) {
        if (grantedIds.isEmpty()) {
            return List.of();
        }
        Map<String, MenuSummary> byId = new HashMap<>(allMenus.size());
        for (MenuSummary menu : allMenus) {
            byId.put(menu.id(), menu);
        }
        Set<String> visibleIds = new HashSet<>();
        for (String id : grantedIds) {
            String cursor = id;
            Set<String> visited = new HashSet<>();
            while (cursor != null && !DirectoryTree.ROOT.equals(cursor) && visited.add(cursor)) {
                MenuSummary node = byId.get(cursor);
                if (node == null) {
                    break;
                }
                visibleIds.add(cursor);
                cursor = node.parentId();
            }
        }
        return allMenus.stream()
                .filter(menu -> visibleIds.contains(menu.id()))
                .toList();
    }
}
