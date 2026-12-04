package com.valcub.modules.tag.domain;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed errors for the tag supporting domain.
 */
public enum TagError implements DomainError {

    NOT_FOUND("BIZ_TAG_NOT_FOUND", "Tag not found"),
    DUPLICATE_NAME("BIZ_TAG_DUPLICATE_NAME", "Tag name already exists");

    private final String code;
    private final String message;

    TagError(String code, String message) {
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
