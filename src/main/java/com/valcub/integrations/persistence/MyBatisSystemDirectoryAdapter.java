package com.valcub.integrations.persistence;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.UserReadPort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * MyBatis-backed adapter implementing fine-grained directory read ports and revision control.
 */
@Component
public class MyBatisSystemDirectoryAdapter
        implements AccessRevisionPort, OrganizationReadPort, MenuReadPort, UserReadPort {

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
    public long bumpRevision() {
        mapper.bumpRevision();
        return currentRevision();
    }

    @Override
    public boolean verifyAndBumpRevision(long expectedRevision) {
        return mapper.verifyAndBumpRevision(expectedRevision) > 0;
    }

    @Override
    public void revokeUserSessions(String userId) {
        if (mapper.incrementUserSessionVersion(userId) == 0) {
            mapper.insertUserSessionVersion(userId);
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
        return mapper.selectOrganizations(ids);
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
    public List<String> listGrantedPermissionsByUserId(String userId) {
        return mapper.selectGrantedPermissionsByUserId(userId);
    }

    @Override
    public boolean existsAllUsers(Set<String> userIds) {
        return userIds == null || userIds.isEmpty()
                || mapper.countExistingUsers(userIds) == userIds.size();
    }

    @Override
    public List<UserSummary> listAllUsers() {
        return mapper.selectAllUsers();
    }
}
