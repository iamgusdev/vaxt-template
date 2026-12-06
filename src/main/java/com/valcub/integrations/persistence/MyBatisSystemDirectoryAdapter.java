package com.valcub.integrations.persistence;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.UrlDataScopePort;
import com.valcub.shared.port.UserReadPort;
import com.valcub.vaxt.context.VaxtContext;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * MyBatis-backed adapter implementing fine-grained directory read ports and revision control.
 */
@Component
public class MyBatisSystemDirectoryAdapter
        implements AccessRevisionPort, OrganizationReadPort, MenuReadPort, UserReadPort, UrlDataScopePort {

    private final SystemDirectoryMapper mapper;

    public MyBatisSystemDirectoryAdapter(SystemDirectoryMapper mapper) {
        this.mapper = mapper;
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
    public void deleteUserSessionVersion(String userId) {
        mapper.deleteUserSessionVersion(userId);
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
    public List<OrganizationSummary> listByIds(Set<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return mapper.selectOrganizationsByIds(ids);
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
    public List<String> listAllPermissionCodes() {
        return mapper.selectAllPermissionCodes();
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
    public Optional<UrlDataScope> resolve(String menuUrl) {
        if (menuUrl == null || menuUrl.isBlank()) {
            return Optional.empty();
        }
        String userId = VaxtContext.currentUserId()
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .orElse(null);
        if (userId == null) {
            return Optional.empty();
        }
        String normalizedUrl = menuUrl.trim();
        List<SystemDirectoryMapper.UrlDataScopeRow> rows = mapper.selectUrlDataScopeRows(userId, normalizedUrl)
                .stream()
                .filter(row -> normalizedUrl.equals(row.menuPath()))
                .toList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        SystemDirectoryMapper.UrlDataScopeRow first = rows.getFirst();
        Map<String, RoleAccumulator> rolesById = new LinkedHashMap<>();
        Map<String, PositionAccumulator> positionsById = new LinkedHashMap<>();
        Set<String> mergedOrgIds = new LinkedHashSet<>();

        for (SystemDirectoryMapper.UrlDataScopeRow row : rows) {
            if ("ROLE".equals(row.groupKind())) {
                RoleAccumulator acc = rolesById.computeIfAbsent(
                        row.groupId(),
                        ignored -> new RoleAccumulator(row.groupId(), row.groupCode(), row.groupName(), row.memberId())
                );
                if (row.orgId() != null && !row.orgId().isBlank()) {
                    acc.orgIds.add(row.orgId());
                    mergedOrgIds.add(row.orgId());
                }
            } else if ("POSITION".equals(row.groupKind())) {
                PositionAccumulator acc = positionsById.computeIfAbsent(
                        row.groupId(),
                        ignored -> new PositionAccumulator(row.groupId(), row.groupCode(), row.groupName())
                );
                if (row.orgId() != null && !row.orgId().isBlank()) {
                    acc.orgIds.add(row.orgId());
                    mergedOrgIds.add(row.orgId());
                }
            }
        }

        List<RoleScope> roles = rolesById.values().stream()
                .map(acc -> new RoleScope(acc.roleId, acc.roleCode, acc.roleName, acc.memberId, acc.orgIds))
                .toList();
        List<PositionScope> positions = positionsById.values().stream()
                .map(acc -> new PositionScope(acc.positionId, acc.positionCode, acc.positionName, acc.orgIds))
                .toList();

        return Optional.of(new UrlDataScope(
                first.userId(),
                first.deptId(),
                first.menuId(),
                first.menuPath(),
                roles,
                positions,
                mergedOrgIds
        ));
    }

    private static final class RoleAccumulator {
        final String roleId;
        final String roleCode;
        final String roleName;
        final long memberId;
        final Set<String> orgIds = new LinkedHashSet<>();

        RoleAccumulator(String roleId, String roleCode, String roleName, long memberId) {
            this.roleId = roleId;
            this.roleCode = roleCode;
            this.roleName = roleName;
            this.memberId = memberId;
        }
    }

    private static final class PositionAccumulator {
        final String positionId;
        final String positionCode;
        final String positionName;
        final Set<String> orgIds = new LinkedHashSet<>();

        PositionAccumulator(String positionId, String positionCode, String positionName) {
            this.positionId = positionId;
            this.positionCode = positionCode;
            this.positionName = positionName;
        }
    }
}
