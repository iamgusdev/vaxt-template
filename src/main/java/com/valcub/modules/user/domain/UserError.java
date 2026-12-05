package com.valcub.modules.user.domain;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the user management domain.
 */
public enum UserError implements DomainError {

    NOT_FOUND("BIZ_USER_NOT_FOUND", "User not found"),
    USERNAME_DUPLICATE("BIZ_USER_USERNAME_DUPLICATE", "Username already exists"),
    USERNAME_BLANK("BIZ_USER_USERNAME_BLANK", "Username must not be blank"),
    GENDER_INVALID("BIZ_USER_GENDER_INVALID", "性别必须是有效的字典整数值"),
    FULL_NAME_BLANK("BIZ_USER_FULL_NAME_BLANK", "Full name must not be blank"),
    ORGANIZATION_DISABLED_OR_MISSING("BIZ_USER_ORGANIZATION_INVALID", "Please select an enabled organization"),
    PASSWORD_INVALID("BIZ_USER_PASSWORD_INVALID", "Password must be at least 6 characters and not exceed 72 bytes"),
    PASSWORD_MISMATCH("BIZ_USER_PASSWORD_MISMATCH", "Passwords do not match"),
    SELF_PROTECTION("BIZ_USER_SELF_PROTECTION", "Cannot disable or delete your own account"),
    REVISION_CONFLICT("BIZ_USER_REVISION_CONFLICT", "Data has been modified by another user, please refresh");

    private final String code;
    private final String message;

    UserError(String code, String message) {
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
