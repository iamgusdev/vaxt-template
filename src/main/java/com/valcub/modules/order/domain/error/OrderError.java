package com.valcub.modules.order.domain.error;

import com.valcub.vaxt.kernel.DomainError;

/**
 * Typed domain errors for the order domain.
 */
public enum OrderError implements DomainError {

    EMPTY_ITEMS("BIZ_ORDER_EMPTY_ITEMS", "Order must contain at least one item"),
    NOT_FOUND("BIZ_ORDER_NOT_FOUND", "Order not found"),
    FORBIDDEN_OWNER("BIZ_ORDER_FORBIDDEN_OWNER", "You do not own this order"),
    INVALID_STATE_FOR_CANCEL("BIZ_ORDER_INVALID_STATE_FOR_CANCEL", "Only unpaid orders can be cancelled"),
    INVALID_STATE_FOR_PAY("BIZ_ORDER_INVALID_STATE_FOR_PAY", "Only unpaid orders can be paid");

    private final String code;
    private final String message;

    OrderError(String code, String message) {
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
