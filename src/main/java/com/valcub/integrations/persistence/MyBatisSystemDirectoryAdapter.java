package com.valcub.integrations.persistence;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.PermissionDataScopePort;
import com.valcub.shared.port.UserReadPort;
import com.valcub.vaxt.context.VaxtContext;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MyBatis-backed adapter implementing fine-grained directory read ports and revision control.
 */
@Component
public class MyBatisSystemDirectoryAdapter
        implements AccessRevisionPort, OrganizationReadPort, MenuReadPort, UserReadPort, PermissionDataScopePort {

    private final SystemDirectoryMapper mapper;
    private final PermissionDataScopeCache permissionDataScopeCache;

    public MyBatisSystemDirectoryAdapter(SystemDirectoryMapper mapper, PermissionDataScopeCache permissionDataScopeCache) {
        this.mapper = mapper;
        this.permissionDataScopeCache = permissionDataScopeCache;
    }

    @Override
    public long currentRevision() {
        Long rev = mapper.selectCurrentRevision();
        return rev == null ? 0L : rev;
    }

    @Override
    public long lockRevision() {
        Long rev = mapper.selectRevisionForUpdate();
        return rev == null ? 0L : rev;
    }

    @Override
    public long bumpRevision() {
        mapper.bumpRevision();
        return currentRevision();
    }

    @Override
    public boolean verifyAndBumpRevision(long expectedRevision) {
        return mapper.verifyAndBumpRevision(expectedRevision) > 0;
    }

    @Override
    public long currentUserSessionVersion(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0L;
        }
        Long version = mapper.selectUserSessionVersion(userId);
        return version == null ? 0L : version;
    }

    @Override
    public void revokeUserSessions(String userId) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        mapper.upsertUserSessionVersion(userId);
    }

    @Override
    public void revokeUserSessions(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String userId : userIds) {
            if (userId != null && !userId.isBlank()) {
                normalized.add(userId.trim());
            }
        }
        if (!normalized.isEmpty()) {
            mapper.upsertUserSessionVersions(normalized);
        }
    }

    @Override
    public boolean existsEnabled(String organizationId) {
        if (organizationId == null || organizationId.isBlank()) {
            return false;
        }
        return mapper.countEnabledOrganization(organizationId) > 0;
    }

    @Override
    public boolean existsAllOrganizations(Set<String> organizationIds) {
        return organizationIds == null || organizationIds.isEmpty()
                || mapper.countExistingOrganizations(organizationIds) == organizationIds.size();
    }

    @Override
    public boolean isOrganizationReferenced(String organizationId) {
        return mapper.countOrganizationReferences(organizationId) > 0;
    }

    @Override
    public List<OrganizationSummary> listAll() {
        return mapper.selectAllOrganizations();
    }

    @Override
    public String findNameById(String organizationId) {
        if (organizationId == null || organizationId.isBlank()) {
            return null;
        }
        return mapper.selectOrganizationName(organizationId);
    }

    @Override
    public boolean existsAllMenus(Set<String> menuIds) {
        return menuIds == null || menuIds.isEmpty()
                || mapper.countExistingMenus(menuIds) == menuIds.size();
    }

    @Override
    public boolean isMenuReferenced(String menuId) {
        return mapper.countMenuReferences(menuId) > 0;
    }

    @Override
    public List<MenuSummary> listAllMenus() {
        return mapper.selectAllMenus();
    }

    @Override
    public List<String> listGrantedMenuIdsByUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        return mapper.selectGrantedMenuIdsByUserId(userId);
    }

    @Override
    public List<String> listGrantedPermissionsByUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        return mapper.selectGrantedPermissionsByUserId(userId);
    }

    @Override
    public List<String> listRoleCodesByUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        return mapper.selectRoleCodesByUserId(userId);
    }

    @Override
    public boolean existsAllUsers(Set<String> userIds) {
        return userIds == null || userIds.isEmpty()
                || mapper.countExistingUsers(userIds) == userIds.size();
    }

    @Override
    public List<UserIdentity> findUsersByIdentity(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String normalized = query.strip();
        return mapper.selectUsersByIdentity(normalized).stream()
                .filter(user -> normalized.equalsIgnoreCase(user.username()) || normalized.equals(user.fullName()))
                .toList();
    }

    @Override
    public List<UserIdentity> findUserIdentitiesByIds(Set<String> userIds) {
        return userIds.isEmpty() ? List.of() : mapper.selectUserIdentitiesByIds(userIds);
    }

    @Override
    public List<UserSummary> listAllUsers() {
        return mapper.selectAllUsers();
    }

    @Override
    public Set<String> resolveOrgIds(String permission) {
        if (permission == null || permission.isBlank()) {
            return Set.of();
        }
        return resolveAllOrgIds().getOrDefault(permission.trim(), Set.of());
    }

    @Override
    public Map<String, Set<String>> resolveAllOrgIds() {
        String userId = VaxtContext.currentUserId()
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .orElse(null);
        if (userId == null) {
            return Map.of();
        }
        long revision = currentRevision();
        Map<String, Set<String>> cached = permissionDataScopeCache.get(revision, userId);
        if (cached != null) {
            return cached;
        }
        Map<String, Set<String>> resolved = aggregatePermissionOrgIds(mapper.selectAllPermissionOrgScopeRows(userId));
        permissionDataScopeCache.put(revision, userId, resolved);
        return resolved;
    }

    private static Map<String, Set<String>> aggregatePermissionOrgIds(List<SystemDirectoryMapper.PermissionOrgScopeRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<String>> byPerm = new LinkedHashMap<>();
        for (SystemDirectoryMapper.PermissionOrgScopeRow row : rows) {
            if (row.permission() == null || row.permission().isBlank()) {
                continue;
            }
            Set<String> orgIds = byPerm.computeIfAbsent(row.permission(), ignored -> new LinkedHashSet<>());
            if (row.orgId() != null && !row.orgId().isBlank()) {
                orgIds.add(row.orgId());
            }
        }
        byPerm.replaceAll((ignored, ids) -> ids.isEmpty() ? Set.of() : Set.copyOf(ids));
        return byPerm.isEmpty() ? Map.of() : Map.copyOf(byPerm);
    }
}
