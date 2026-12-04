package com.valcub.shared.domain;

import com.valcub.shared.vo.Money;

import java.math.BigDecimal;

/**
 * Shared pure-function tax calculation policy.
 */
public final class TaxCalculationPolicy {

    private static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.06");

    private TaxCalculationPolicy() {
    }

    public static Money calculateTax(Money subtotal) {
        return new Money(subtotal.amount().multiply(DEFAULT_TAX_RATE), subtotal.currency());
    }
}
