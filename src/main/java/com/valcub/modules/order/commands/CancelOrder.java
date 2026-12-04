package com.valcub.modules.order.commands;

import com.valcub.modules.order.domain.error.OrderError;
import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.domain.rule.OrderDecider;
import com.valcub.modules.order.repository.OrderRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Vertical slice for cancelling an unpaid order ({@code POST /api/orders/{orderId}/cancel}).
 */
@RestController
public class CancelOrder {

    public record Request(String reason) {
    }

    public record Response(long orderId, String status) {
    }

    private final OrderRepository orderRepository;
    private final ClockProvider clockProvider;
    private final EventPublisher eventPublisher;

    public CancelOrder(
            OrderRepository orderRepository,
            ClockProvider clockProvider,
            EventPublisher eventPublisher
    ) {
        this.orderRepository = orderRepository;
        this.clockProvider = clockProvider;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/api/orders/{orderId}/cancel")
    public ApiResponse<Response> handle(
            @PathVariable long orderId,
            @RequestBody(required = false) Request request,
            CurrentUser user
    ) {
        Optional<Order> existingOpt = orderRepository.findById(new OrderId(orderId));
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(OrderError.NOT_FOUND);
        }
        String reason = request != null ? request.reason() : null;
        return OrderDecider.cancel(existingOpt.get(), user.userId(), reason, clockProvider.now())
                .fold(
                        outcome -> {
                            orderRepository.save(outcome.newState());
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(orderId, outcome.newState().status()));
                        },
                        ApiResponse::fail
                );
    }
}
