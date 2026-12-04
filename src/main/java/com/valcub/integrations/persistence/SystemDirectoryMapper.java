package com.valcub.integrations.persistence;

import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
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

    int bumpRevision();

    int verifyAndBumpRevision(@Param("expectedRevision") long expectedRevision);

    int incrementUserSessionVersion(@Param("userId") String userId);

    int insertUserSessionVersion(@Param("userId") String userId);

    int deleteUserSessionVersion(@Param("userId") String userId);

    int countEnabledOrganization(@Param("organizationId") String organizationId);

    String selectOrganizationName(@Param("organizationId") String organizationId);

    int countOrganizationReferences(@Param("organizationId") String organizationId);

    int countMenuReferences(@Param("menuId") String menuId);

    List<String> selectGrantedPermissionsByUserId(@Param("userId") String userId);

    List<UserSummary> selectAllUsers();

    List<MenuSummary> selectAllMenus();

    List<OrganizationSummary> selectOrganizations(@Param("ids") Collection<String> ids);

    int countExistingOrganizations(@Param("ids") Collection<String> ids);

    int countExistingMenus(@Param("ids") Collection<String> ids);

    int countExistingUsers(@Param("ids") Collection<String> ids);
}
