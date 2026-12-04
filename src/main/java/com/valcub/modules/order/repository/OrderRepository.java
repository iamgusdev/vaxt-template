package com.valcub.modules.order.repository;

import com.valcub.modules.order.domain.model.Order;
import com.valcub.modules.order.domain.model.OrderId;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sample repository for {@link Order} aggregates.
 * Replace with your project's ORM (MyBatis-Plus, JPA, jOOQ, etc.) without changing domain rules.
 */
@Repository
public class OrderRepository {

    private final ConcurrentHashMap<Long, Order> store = new ConcurrentHashMap<>();

    public void save(Order order) {
        store.put(order.id().value(), order);
    }

    public Optional<Order> findById(OrderId orderId) {
        return Optional.ofNullable(store.get(orderId.value()));
    }

    public PageResult<Order> findByBuyer(long buyerId, PageQuery query) {
        List<Order> all = store.values().stream()
                .filter(o -> o.buyerId() == buyerId)
                .sorted(Comparator.comparing(Order::createdAt).reversed())
                .toList();
        int from = (int) Math.min(query.offset(), all.size());
        int to = Math.min(from + query.size(), all.size());
        return PageResult.of(all.subList(from, to), all.size(), query);
    }
}
