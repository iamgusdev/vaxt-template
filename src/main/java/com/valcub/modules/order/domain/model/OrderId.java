package com.valcub.modules.order.domain.model;

/**
 * Strongly-typed order identifier.
 */
public record OrderId(long value) {

    public OrderId {
        if (value <= 0) {
            throw new IllegalArgumentException("OrderId must be positive");
        }
    }
}
