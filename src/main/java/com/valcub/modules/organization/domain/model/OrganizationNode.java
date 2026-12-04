package com.valcub.modules.organization.domain.model;

import com.valcub.vaxt.kernel.VersionedAggregate;

/**
 * Organization aggregate node in {@code sys_org}.
 */
public record OrganizationNode(
        String id,
        String parentId,
        String name,
        int level,
        boolean enabled,
        long version
) implements VersionedAggregate {
}
