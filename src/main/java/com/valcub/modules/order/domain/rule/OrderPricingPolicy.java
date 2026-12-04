package com.valcub.modules.order.domain.rule;

import com.valcub.modules.order.domain.model.OrderItem;
import com.valcub.shared.domain.TaxCalculationPolicy;
import com.valcub.shared.vo.Money;

import java.util.List;

/**
 * Pure pricing policy for computing order totals including tax.
 */
public final class OrderPricingPolicy {

    private OrderPricingPolicy() {
    }

    public static Money calculateTotal(List<OrderItem> items) {
        Money subtotal = Money.zero(Money.CNY);
        for (OrderItem item : items) {
            subtotal = subtotal.add(item.lineTotal());
        }
        Money tax = TaxCalculationPolicy.calculateTax(subtotal);
        return subtotal.add(tax);
    }
}
