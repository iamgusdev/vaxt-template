package com.valcub.modules.order.domain.rule;

import com.valcub.modules.order.domain.error.OrderError;
import com.valcub.modules.order.domain.event.OrderEvent;
import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.domain.model.OrderItem;
import com.valcub.shared.vo.Money;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;

import java.time.Instant;
import java.util.List;

/**
 * Pure functional decider governing order creation, payment, and cancellation.
 * Zero Spring, IO, or persistence dependencies.
 */
public final class OrderDecider {

    private OrderDecider() {
    }

    public static Result<CommandOutcome<Order, OrderEvent>, OrderError> create(
            OrderId orderId,
            long buyerId,
            List<OrderItem> items,
            Instant now
    ) {
        if (items == null || items.isEmpty()) {
            return Result.err(OrderError.EMPTY_ITEMS);
        }
        Money total = OrderPricingPolicy.calculateTotal(items);
        Order.UnpaidOrder order = new Order.UnpaidOrder(orderId, buyerId, items, total, now, 1L);
        OrderEvent event = new OrderEvent.OrderCreated(orderId, buyerId, total, now);
        return Result.ok(CommandOutcome.of(order, event));
    }

    public static Result<CommandOutcome<Order, OrderEvent>, OrderError> pay(
            Order current,
            long actorId,
            Instant now
    ) {
        if (current.buyerId() != actorId) {
            return Result.err(OrderError.FORBIDDEN_OWNER);
        }
        return switch (current) {
            case Order.UnpaidOrder unpaid -> {
                Order.PaidOrder paid = new Order.PaidOrder(
                        unpaid.id(),
                        unpaid.buyerId(),
                        unpaid.items(),
                        unpaid.totalAmount(),
                        unpaid.createdAt(),
                        now,
                        unpaid.version() + 1L
                );
                yield Result.ok(CommandOutcome.of(paid, new OrderEvent.OrderPaid(unpaid.id(), unpaid.buyerId(), now)));
            }
            case Order.PaidOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_PAY);
            case Order.ShippedOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_PAY);
            case Order.CancelledOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_PAY);
        };
    }

    public static Result<CommandOutcome<Order, OrderEvent>, OrderError> cancel(
            Order current,
            long actorId,
            String reason,
            Instant now
    ) {
        if (current.buyerId() != actorId) {
            return Result.err(OrderError.FORBIDDEN_OWNER);
        }
        return switch (current) {
            case Order.UnpaidOrder unpaid -> {
                String safeReason = (reason == null || reason.isBlank()) ? "Cancelled by buyer" : reason.trim();
                Order.CancelledOrder cancelled = new Order.CancelledOrder(
                        unpaid.id(),
                        unpaid.buyerId(),
                        unpaid.items(),
                        unpaid.totalAmount(),
                        unpaid.createdAt(),
                        now,
                        safeReason,
                        unpaid.version() + 1L
                );
                yield Result.ok(CommandOutcome.of(
                        cancelled,
                        new OrderEvent.OrderCancelled(unpaid.id(), unpaid.buyerId(), safeReason, now)
                ));
            }
            case Order.PaidOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_CANCEL);
            case Order.ShippedOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_CANCEL);
            case Order.CancelledOrder ignored -> Result.err(OrderError.INVALID_STATE_FOR_CANCEL);
        };
    }
}
