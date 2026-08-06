package com.ffms.resqeats.marketplace.order.repository;

import com.ffms.resqeats.marketplace.order.entity.Order;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for the spec Order aggregate. Named {@code MktOrderRepository} to
 * avoid a bean-name collision with the legacy {@code order.repository.OrderRepository}.
 */
@Repository
public interface MktOrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);

    Page<Order> findByCustomerIdAndStatusOrderByCreatedAtDesc(Long customerId, OrderStatus status, Pageable pageable);

    Page<Order> findByRestaurantIdOrderByCreatedAtDesc(Long restaurantId, Pageable pageable);

    Page<Order> findByRestaurantIdAndStatusOrderByCreatedAtDesc(Long restaurantId, OrderStatus status, Pageable pageable);

    /** For sales reporting (all-time or filtered in service). */
    List<Order> findByRestaurantId(Long restaurantId);
}
