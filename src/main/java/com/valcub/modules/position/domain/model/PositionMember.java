package com.valcub.modules.position.domain.model;

import java.util.Set;

/**
 * Position member; member-level organization scopes are cleared at the position boundary.
 */
public record PositionMember(String userId, Set<String> organizationIds) {

    public PositionMember {
        organizationIds = organizationIds == null ? Set.of() : Set.copyOf(organizationIds);
    }
}
