package com.valcub.modules.order.domain.event;

import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.shared.vo.Money;
import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Domain events emitted by {@code OrderDecider}.
 */
public sealed interface OrderEvent extends DomainEvent
        permits OrderEvent.OrderCreated, OrderEvent.OrderPaid, OrderEvent.OrderCancelled {

    record OrderCreated(OrderId orderId, long buyerId, Money totalAmount, Instant occurredAt) implements OrderEvent {
    }

    record OrderPaid(OrderId orderId, long buyerId, Instant occurredAt) implements OrderEvent {
    }

    record OrderCancelled(OrderId orderId, long buyerId, String reason, Instant occurredAt) implements OrderEvent {
    }
}
