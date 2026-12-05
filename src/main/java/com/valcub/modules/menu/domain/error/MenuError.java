package com.valcub.modules.menu.domain.error;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the menu domain.
 */
public enum MenuError implements DomainError {

    NOT_FOUND("BIZ_MENU_NOT_FOUND", "Menu not found"),
    INVALID_NAME("BIZ_MENU_INVALID_NAME", "Menu name is required"),
    INVALID_KIND("BIZ_MENU_INVALID_KIND", "Menu kind is required"),
    INVALID_HIERARCHY("BIZ_MENU_INVALID_HIERARCHY", "Invalid menu hierarchy or max depth exceeded"),
    INVALID_PARENT_KIND("BIZ_MENU_INVALID_PARENT_KIND", "Menu kind is not allowed under the specified parent"),
    INVALID_CHILD_KIND("BIZ_MENU_INVALID_CHILD_KIND", "Menu kind is incompatible with existing child menus"),
    INVALID_PATH("BIZ_MENU_INVALID_PATH", "Invalid in-app page path"),
    INVALID_PERMISSION("BIZ_MENU_INVALID_PERMISSION", "Invalid permission identifier"),
    DUPLICATE_PATH("BIZ_MENU_DUPLICATE_PATH", "Menu path already exists"),
    DUPLICATE_PERMISSION("BIZ_MENU_DUPLICATE_PERMISSION", "Menu permission already exists"),
    HAS_CHILDREN("BIZ_MENU_HAS_CHILDREN", "Remove child menus before deleting"),
    REFERENCED("BIZ_MENU_REFERENCED", "Menu is referenced by roles or positions"),
    INVALID_REORDER_SIBLINGS("BIZ_MENU_INVALID_REORDER_SIBLINGS", "Reorder ids must match all siblings under the parent"),
    REVISION_CONFLICT("BIZ_MENU_REVISION_CONFLICT", "Access revision conflict, please refresh and retry"),
    INVALID_ACTION("BIZ_MENU_INVALID_ACTION", "Unsupported menu option action");

    private final String code;
    private final String message;

    MenuError(String code, String message) {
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
