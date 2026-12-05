package com.valcub.modules.organization.domain.error;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the organization domain.
 */
public enum OrganizationError implements DomainError {

    NOT_FOUND("BIZ_ORG_NOT_FOUND", "Organization not found"),
    INVALID_NAME("BIZ_ORG_INVALID_NAME", "Organization name is required"),
    INVALID_HIERARCHY("BIZ_ORG_INVALID_HIERARCHY", "Invalid organization hierarchy or max depth exceeded"),
    HAS_CHILDREN("BIZ_ORG_HAS_CHILDREN", "Remove child organizations before deleting"),
    REFERENCED("BIZ_ORG_REFERENCED", "Organization is referenced by users, groups, or data scopes"),
    REVISION_CONFLICT("BIZ_ORG_REVISION_CONFLICT", "Access revision conflict, please refresh and retry"),
    INVALID_ACTION("BIZ_ORG_INVALID_ACTION", "Unsupported organization option action");

    private final String code;
    private final String message;

    OrganizationError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
