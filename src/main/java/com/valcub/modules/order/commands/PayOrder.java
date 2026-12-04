package com.valcub.modules.order.commands;

import com.valcub.modules.order.domain.error.OrderError;
import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.domain.rule.OrderDecider;
import com.valcub.modules.order.repository.OrderRepository;
import com.valcub.shared.events.OrderPaidIntegrationEvent;
import com.valcub.vaxt.autoconfigure.redis.DistributedLockHelper;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.ResponseCode;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Optional;

/**
 * Vertical slice for paying an unpaid order ({@code POST /api/orders/{orderId}/pay}).
 * Demonstrates {@link OrderDecider#pay}, optional {@link DistributedLockHelper} concurrency guard,
 * and publishing a cross-module {@link OrderPaidIntegrationEvent}.
 */
@RestController
public class PayOrder {

    public record Response(long orderId, String status, Instant paidAt) {
    }

    private final OrderRepository orderRepository;
    private final ClockProvider clockProvider;
    private final EventPublisher eventPublisher;
    private final ObjectProvider<DistributedLockHelper> lockHelperProvider;

    public PayOrder(
            OrderRepository orderRepository,
            ClockProvider clockProvider,
            EventPublisher eventPublisher,
            ObjectProvider<DistributedLockHelper> lockHelperProvider
    ) {
        this.orderRepository = orderRepository;
        this.clockProvider = clockProvider;
        this.eventPublisher = eventPublisher;
        this.lockHelperProvider = lockHelperProvider;
    }

    @PostMapping("/api/orders/{orderId}/pay")
    public ApiResponse<Response> handle(@PathVariable long orderId, CurrentUser user) {
        DistributedLockHelper lockHelper = lockHelperProvider.getIfAvailable();
        if (lockHelper != null) {
            return lockHelper.executeWithLock(
                    "lock:order:pay:" + orderId,
                    500L,
                    5000L,
                    () -> doPay(orderId, user),
                    () -> ApiResponse.fail(ResponseCode.REQ_TOO_MANY_REQUESTS, "Order payment in progress")
            );
        }
        return doPay(orderId, user);
    }

    private ApiResponse<Response> doPay(long orderId, CurrentUser user) {
        Optional<Order> existingOpt = orderRepository.findById(new OrderId(orderId));
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(OrderError.NOT_FOUND);
        }
        Instant now = clockProvider.now();
        return OrderDecider.pay(existingOpt.get(), user.userId(), now)
                .fold(
                        outcome -> {
                            Order.PaidOrder paid = (Order.PaidOrder) outcome.newState();
                            orderRepository.save(paid);
                            eventPublisher.publishAll(outcome.events());
                            eventPublisher.publish(new OrderPaidIntegrationEvent(orderId, user.userId(), now));
                            return ApiResponse.ok(new Response(orderId, paid.status(), paid.paidAt()));
                        },
                        ApiResponse::fail
                );
    }
}
