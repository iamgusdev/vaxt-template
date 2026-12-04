package com.valcub.modules.order.domain.model;

import com.valcub.shared.vo.Money;
import com.valcub.vaxt.kernel.VersionedAggregate;

import java.time.Instant;
import java.util.List;

/**
 * Order aggregate modeled as a sealed state machine.
 */
public sealed interface Order extends VersionedAggregate
        permits Order.UnpaidOrder, Order.PaidOrder, Order.ShippedOrder, Order.CancelledOrder {

    OrderId id();

    long buyerId();

    List<OrderItem> items();

    Money totalAmount();

    Instant createdAt();

    default String status() {
        return switch (this) {
            case UnpaidOrder ignored -> "UNPAID";
            case PaidOrder ignored -> "PAID";
            case ShippedOrder ignored -> "SHIPPED";
            case CancelledOrder ignored -> "CANCELLED";
        };
    }

    record UnpaidOrder(
            OrderId id,
            long buyerId,
            List<OrderItem> items,
            Money totalAmount,
            Instant createdAt,
            long version
    ) implements Order {
        public UnpaidOrder {
            items = List.copyOf(items);
        }
    }

    record PaidOrder(
            OrderId id,
            long buyerId,
            List<OrderItem> items,
            Money totalAmount,
            Instant createdAt,
            Instant paidAt,
            long version
    ) implements Order {
        public PaidOrder {
            items = List.copyOf(items);
        }
    }

    record ShippedOrder(
            OrderId id,
            long buyerId,
            List<OrderItem> items,
            Money totalAmount,
            Instant createdAt,
            Instant paidAt,
            Instant shippedAt,
            long version
    ) implements Order {
        public ShippedOrder {
            items = List.copyOf(items);
        }
    }

    record CancelledOrder(
            OrderId id,
            long buyerId,
            List<OrderItem> items,
            Money totalAmount,
            Instant createdAt,
            Instant cancelledAt,
            String reason,
            long version
    ) implements Order {
        public CancelledOrder {
            items = List.copyOf(items);
        }
    }
}
