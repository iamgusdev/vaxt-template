package com.valcub.modules.position.domain.error;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the position domain.
 */
public enum PositionError implements DomainError {

    NOT_FOUND("BIZ_POSITION_NOT_FOUND", "Position not found"),
    CODE_EXISTS("BIZ_POSITION_CODE_EXISTS", "Position code already exists"),
    INVALID_CODE("BIZ_POSITION_INVALID_CODE", "Position code must not be blank"),
    INVALID_NAME("BIZ_POSITION_INVALID_NAME", "Position name must not be blank"),
    ORGANIZATION_REQUIRED("BIZ_POSITION_ORGANIZATION_REQUIRED", "Position organization is required"),
    EMPTY_POSITION_SCOPE("BIZ_POSITION_EMPTY_SCOPE", "Position data scope must include at least one organization"),
    DUPLICATE_MEMBER("BIZ_POSITION_DUPLICATE_MEMBER", "Each user can only be added once to a position"),
    MENU_NOT_FOUND("BIZ_POSITION_MENU_NOT_FOUND", "One or more referenced menus do not exist"),
    USER_NOT_FOUND("BIZ_POSITION_USER_NOT_FOUND", "One or more referenced users do not exist"),
    ORGANIZATION_NOT_FOUND("BIZ_POSITION_ORGANIZATION_NOT_FOUND", "One or more referenced organizations do not exist"),
    REVISION_CONFLICT("BIZ_POSITION_REVISION_CONFLICT", "Position configuration has been modified, please refresh");

    private final String code;
    private final String message;

    PositionError(String code, String message) {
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
