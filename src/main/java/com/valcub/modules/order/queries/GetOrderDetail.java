package com.valcub.modules.order.queries;

import com.valcub.modules.order.domain.error.OrderError;
import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.repository.OrderRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * Vertical slice for fetching order details ({@code GET /api/orders/{orderId}}).
 */
@RestController
public class GetOrderDetail {

    public record Response(
            long orderId,
            long buyerId,
            String status,
            BigDecimal totalAmount,
            Instant createdAt
    ) {
    }

    private final OrderRepository orderRepository;

    public GetOrderDetail(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @GetMapping("/api/orders/{orderId}")
    public ApiResponse<Response> handle(@PathVariable long orderId, CurrentUser user) {
        Optional<Order> orderOpt = orderRepository.findById(new OrderId(orderId));
        if (orderOpt.isEmpty()) {
            return ApiResponse.fail(OrderError.NOT_FOUND);
        }
        Order order = orderOpt.get();
        if (order.buyerId() != user.userId()) {
            return ApiResponse.fail(OrderError.FORBIDDEN_OWNER);
        }
        return ApiResponse.ok(new Response(
                order.id().value(),
                order.buyerId(),
                order.status(),
                order.totalAmount().amount(),
                order.createdAt()
        ));
    }
}
