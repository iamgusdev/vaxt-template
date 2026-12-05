package com.valcub.shared.port;

import java.util.List;
import java.util.Set;

/**
 * Fine-grained read-only port for organization directory queries and reference checks.
 */
public interface OrganizationReadPort {

    record OrganizationSummary(String id, String parentId, String name, int level, boolean enabled) {
    }

    boolean existsEnabled(String organizationId);

    boolean existsAllOrganizations(Set<String> organizationIds);

    boolean isOrganizationReferenced(String organizationId);

    List<OrganizationSummary> listByIds(Set<String> ids);

    List<OrganizationSummary> listAll();

    String findNameById(String organizationId);
}
