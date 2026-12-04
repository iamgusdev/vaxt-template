package com.valcub.modules.role.domain.model;

import java.util.List;
import java.util.Set;

/**
 * Full role configuration including menu grants and member data scopes.
 */
public record RoleDetail(RoleGroup group, Set<String> menuIds, List<RoleMember> members) {

    public RoleDetail {
        menuIds = menuIds == null ? Set.of() : Set.copyOf(menuIds);
        members = members == null ? List.of() : List.copyOf(members);
    }
}
