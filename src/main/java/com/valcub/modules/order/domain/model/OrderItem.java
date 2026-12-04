package com.valcub.modules.order.domain.model;

import com.valcub.shared.vo.Money;

import java.util.Objects;

/**
 * Line item within an order.
 */
public record OrderItem(
        long skuId,
        String skuName,
        int quantity,
        Money unitPrice
) {
    public OrderItem {
        Objects.requireNonNull(skuName, "skuName must not be null");
        Objects.requireNonNull(unitPrice, "unitPrice must not be null");
        if (skuId <= 0) {
            throw new IllegalArgumentException("skuId must be positive");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }

    public Money lineTotal() {
        return unitPrice.multiply(quantity);
    }
}
