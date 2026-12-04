package com.valcub.modules.order.domain;

import com.valcub.modules.order.domain.error.OrderError;
import com.valcub.modules.order.domain.event.OrderEvent;
import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.domain.model.OrderItem;
import com.valcub.modules.order.domain.rule.OrderDecider;
import com.valcub.shared.vo.Money;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zero-Spring, zero-Mock pure unit tests for {@link OrderDecider}.
 */
class OrderDeciderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

    @Test
    void createComputesTotalWithTaxAndEmitsOrderCreated() {
        List<OrderItem> items = List.of(
                new OrderItem(101L, "Keyboard", 2, Money.cny(new BigDecimal("100.00")))
        );

        Result<CommandOutcome<Order, OrderEvent>, OrderError> result =
                OrderDecider.create(new OrderId(1L), 1001L, items, NOW);

        assertThat(result.isOk()).isTrue();
        CommandOutcome<Order, OrderEvent> outcome = result.fold(v -> v, e -> null);
        assertThat(outcome.newState()).isInstanceOf(Order.UnpaidOrder.class);
        assertThat(outcome.newState().totalAmount().amount()).isEqualByComparingTo("212.00");
        assertThat(outcome.events()).containsExactly(
                new OrderEvent.OrderCreated(new OrderId(1L), 1001L, Money.cny(new BigDecimal("212.00")), NOW)
        );
    }

    @Test
    void createRejectsEmptyItems() {
        Result<CommandOutcome<Order, OrderEvent>, OrderError> result =
                OrderDecider.create(new OrderId(1L), 1001L, List.of(), NOW);

        assertThat(result.isErr()).isTrue();
        OrderError error = result.fold(v -> null, e -> e);
        assertThat(error).isEqualTo(OrderError.EMPTY_ITEMS);
    }

    @Test
    void payAndCancelEnforceStateMachineAndOwnership() {
        List<OrderItem> items = List.of(new OrderItem(101L, "Mouse", 1, Money.cny(new BigDecimal("50.00"))));
        Order unpaid = OrderDecider.create(new OrderId(2L), 1001L, items, NOW)
                .fold(CommandOutcome::newState, e -> null);

        // Wrong owner cannot cancel
        OrderError forbidden = OrderDecider.cancel(unpaid, 9999L, "test", NOW)
                .fold(v -> null, e -> e);
        assertThat(forbidden).isEqualTo(OrderError.FORBIDDEN_OWNER);

        // Pay transitions Unpaid -> Paid
        Order paid = OrderDecider.pay(unpaid, 1001L, NOW.plusSeconds(10))
                .fold(CommandOutcome::newState, e -> null);
        assertThat(paid).isInstanceOf(Order.PaidOrder.class);
        assertThat(paid.version()).isEqualTo(2L);

        // Paid order cannot be cancelled
        OrderError invalidCancel = OrderDecider.cancel(paid, 1001L, "too late", NOW.plusSeconds(20))
                .fold(v -> null, e -> e);
        assertThat(invalidCancel).isEqualTo(OrderError.INVALID_STATE_FOR_CANCEL);
    }
}
