package com.valcub.modules.role.domain.model;

import java.util.Set;

/**
 * Role member with member-level organization data scope.
 */
public record RoleMember(String userId, Set<String> organizationIds) {

    public RoleMember {
        organizationIds = organizationIds == null ? Set.of() : Set.copyOf(organizationIds);
    }
}
