package com.valcub.integrations.persistence;

import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.shared.port.UserReadPort.UserIdentity;
import com.valcub.shared.port.UserReadPort.UserSummary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper backing cross-module directory lookups and access revision control.
 */
@Mapper
public interface SystemDirectoryMapper {

    Long selectCurrentRevision();

    Long selectRevisionForUpdate();

    int bumpRevision();

    int verifyAndBumpRevision(@Param("expectedRevision") long expectedRevision);

    Long selectUserSessionVersion(@Param("userId") String userId);

    int upsertUserSessionVersion(@Param("userId") String userId);

    int upsertUserSessionVersions(@Param("userIds") Collection<String> userIds);

    int deleteUserSessionVersion(@Param("userId") String userId);

    int countEnabledOrganization(@Param("organizationId") String organizationId);

    String selectOrganizationName(@Param("organizationId") String organizationId);

    int countOrganizationReferences(@Param("organizationId") String organizationId);

    int countMenuReferences(@Param("menuId") String menuId);

    List<String> selectGrantedMenuIdsByUserId(@Param("userId") String userId);

    List<String> selectGrantedPermissionsByUserId(@Param("userId") String userId);

    List<String> selectAllPermissionCodes();

    List<String> selectRoleCodesByUserId(@Param("userId") String userId);

    List<UserSummary> selectAllUsers();

    List<UserIdentity> selectUsersByIdentity(@Param("q") String query);

    List<UserIdentity> selectUserIdentitiesByIds(@Param("ids") Collection<String> userIds);

    List<MenuSummary> selectAllMenus();

    List<OrganizationSummary> selectAllOrganizations();

    List<OrganizationSummary> selectOrganizationsByIds(@Param("ids") Collection<String> ids);

    int countExistingOrganizations(@Param("ids") Collection<String> ids);

    int countExistingMenus(@Param("ids") Collection<String> ids);

    int countExistingUsers(@Param("ids") Collection<String> ids);

    record UrlDataScopeRow(
            String userId,
            String deptId,
            String menuId,
            String menuPath,
            String groupId,
            String groupKind,
            String groupCode,
            String groupName,
            long memberId,
            String orgId
    ) {
    }

    List<UrlDataScopeRow> selectUrlDataScopeRows(
            @Param("userId") String userId,
            @Param("menuUrl") String menuUrl
    );
}
