package com.valcub.shared.port;

import java.util.List;
import java.util.Set;

/**
 * Fine-grained read-only port for menu directory queries and existence checks.
 */
public interface MenuReadPort {

    record MenuSummary(
            String id,
            String parentId,
            String name,
            String kind,
            String path,
            String permission,
            int sortOrder,
            boolean visible,
            boolean cacheable,
            String icon,
            boolean openInNewTab,
            String dataPageId
    ) {
    }

    boolean existsAllMenus(Set<String> menuIds);

    boolean isMenuReferenced(String menuId);

    List<MenuSummary> listAllMenus();

    List<String> listGrantedMenuIdsByUserId(String userId);

    List<String> listGrantedPermissionsByUserId(String userId);

    List<String> listAllPermissionCodes();

    List<String> listRoleCodesByUserId(String userId);
}
