package com.valcub.modules.role.domain.error;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the role domain.
 */
public enum RoleError implements DomainError {

    NOT_FOUND("BIZ_ROLE_NOT_FOUND", "Role not found"),
    CODE_EXISTS("BIZ_ROLE_CODE_EXISTS", "Role code already exists"),
    INVALID_CODE("BIZ_ROLE_INVALID_CODE", "Role code must not be blank"),
    INVALID_NAME("BIZ_ROLE_INVALID_NAME", "Role name must not be blank"),
    DUPLICATE_MEMBER("BIZ_ROLE_DUPLICATE_MEMBER", "Each user can only be added once to a role"),
    EMPTY_MEMBER_SCOPE("BIZ_ROLE_EMPTY_MEMBER_SCOPE", "Each role member must have at least one organization scope"),
    MENU_NOT_FOUND("BIZ_ROLE_MENU_NOT_FOUND", "One or more referenced menus do not exist"),
    USER_NOT_FOUND("BIZ_ROLE_USER_NOT_FOUND", "One or more referenced users do not exist"),
    ORGANIZATION_NOT_FOUND("BIZ_ROLE_ORGANIZATION_NOT_FOUND", "One or more referenced organizations do not exist"),
    REVISION_CONFLICT("BIZ_ROLE_REVISION_CONFLICT", "Role configuration has been modified, please refresh");

    private final String code;
    private final String message;

    RoleError(String code, String message) {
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
