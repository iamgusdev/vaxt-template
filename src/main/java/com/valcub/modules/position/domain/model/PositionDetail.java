package com.valcub.modules.position.domain.model;

import java.util.List;
import java.util.Set;

/**
 * Full position configuration including menu grants, position-level organization scope, and members.
 */
public record PositionDetail(
        PositionGroup group,
        Set<String> menuIds,
        Set<String> organizationIds,
        List<PositionMember> members
) {

    public PositionDetail {
        menuIds = menuIds == null ? Set.of() : Set.copyOf(menuIds);
        organizationIds = organizationIds == null ? Set.of() : Set.copyOf(organizationIds);
        members = members == null ? List.of() : List.copyOf(members);
    }
}
