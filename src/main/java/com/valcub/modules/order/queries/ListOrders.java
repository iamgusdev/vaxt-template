package com.valcub.modules.order.queries;

import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.repository.OrderRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for listing the current user's orders ({@code GET /api/orders}).
 */
@RestController
public class ListOrders {

    public record OrderSummary(long orderId, String status, BigDecimal totalAmount, Instant createdAt) {
    }

    private final OrderRepository orderRepository;

    public ListOrders(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @GetMapping("/api/orders")
    public ApiResponse<PageResult<OrderSummary>> handle(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            CurrentUser user
    ) {
        PageResult<Order> result = orderRepository.findByBuyer(user.userId(), new PageQuery(page, size));
        List<OrderSummary> items = result.items().stream()
                .map(o -> new OrderSummary(o.id().value(), o.status(), o.totalAmount().amount(), o.createdAt()))
                .toList();
        return ApiResponse.ok(new PageResult<>(items, result.total(), result.page(), result.size()));
    }
}
