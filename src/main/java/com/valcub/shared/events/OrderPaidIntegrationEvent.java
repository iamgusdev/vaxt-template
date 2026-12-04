package com.valcub.shared.events;

import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Cross-module integration event published when an order is paid.
 */
public record OrderPaidIntegrationEvent(long orderId, long userId, Instant paidAt) implements DomainEvent {
}
