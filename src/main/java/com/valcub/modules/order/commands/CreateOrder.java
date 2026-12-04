package com.valcub.modules.order.commands;

import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.modules.order.domain.model.OrderItem;
import com.valcub.modules.order.domain.rule.OrderDecider;
import com.valcub.modules.order.repository.OrderRepository;
import com.valcub.shared.vo.Money;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Vertical slice for creating an order ({@code POST /api/orders}).
 * Demonstrates sandwich orchestration: validate &amp; gather inputs -> pure {@link OrderDecider} -> persist &amp; publish.
 */
@RestController
public class CreateOrder {

    public record ItemReq(
            @Min(1) long skuId,
            @NotBlank String skuName,
            @Min(1) int quantity,
            @NotNull @DecimalMin("0.01") BigDecimal unitPrice
    ) {
    }

    public record Request(@NotEmpty List<@Valid ItemReq> items) {
    }

    public record Response(long orderId, String status, BigDecimal totalAmount) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final OrderRepository orderRepository;
    private final EventPublisher eventPublisher;

    public CreateOrder(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            OrderRepository orderRepository,
            EventPublisher eventPublisher
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.orderRepository = orderRepository;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/api/orders")
    public ApiResponse<Response> handle(@Valid @RequestBody Request request, CurrentUser user) {
        OrderId orderId = new OrderId(idGenerator.nextId());
        List<OrderItem> domainItems = request.items().stream()
                .map(i -> new OrderItem(i.skuId(), i.skuName(), i.quantity(), Money.cny(i.unitPrice())))
                .toList();

        return OrderDecider.create(orderId, user.userId(), domainItems, clockProvider.now())
                .fold(
                        outcome -> {
                            orderRepository.save(outcome.newState());
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(
                                    outcome.newState().id().value(),
                                    outcome.newState().status(),
                                    outcome.newState().totalAmount().amount()
                            ));
                        },
                        ApiResponse::fail
                );
    }
}
