package com.ffms.resqeats.marketplace.order;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.notification.NotificationService;
import com.ffms.resqeats.marketplace.notification.enums.NotificationType;
import com.ffms.resqeats.marketplace.order.dto.CreateOrderRequest;
import com.ffms.resqeats.marketplace.order.dto.OrderDto;
import com.ffms.resqeats.marketplace.order.entity.Order;
import com.ffms.resqeats.marketplace.order.entity.OrderItem;
import com.ffms.resqeats.marketplace.order.entity.OrderStatusEvent;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import com.ffms.resqeats.marketplace.order.repository.MktOrderRepository;
import com.ffms.resqeats.marketplace.realtime.RealtimeService;
import com.ffms.resqeats.marketplace.restaurant.RestaurantService;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope.FieldDetail;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import com.ffms.resqeats.user.entity.User;
import com.ffms.resqeats.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Order lifecycle per BACKEND_SPEC.md §6.6–6.7 and the §8 state machine.
 * All transitions are explicit (no auto-advancer). Every mutation emits
 * realtime
 * events and persists notifications.
 */
@Service("marketplaceOrderService")
@RequiredArgsConstructor
public class OrderService {

    private final MktOrderRepository orderRepository;
    private final FoodListingRepository listingRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final RestaurantService restaurantService;
    private final NotificationService notificationService;
    private final RealtimeService realtimeService;
    private final OrderMapper orderMapper;

    // ===================== Customer =====================
    @Transactional
    public OrderDto placeOrder(Long customerId, CreateOrderRequest request) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(ApiException::unauthenticated);

        // Merge duplicate lines by listingId so stock is validated against the total.
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (CreateOrderRequest.Item item : request.getItems()) {
            quantities.merge(item.getListingId(), item.getQuantity(), Integer::sum);
        }

        // Row-lock every listing to prevent overselling.
        Map<Long, FoodListing> listings = new LinkedHashMap<>();
        Long restaurantId = null;
        for (Long listingId : quantities.keySet()) {
            FoodListing listing = listingRepository.findByIdForUpdate(listingId)
                    .orElseThrow(() -> ApiException.notFound("LISTING_NOT_FOUND",
                            "One or more listings could not be found."));
            if (restaurantId == null) {
                restaurantId = listing.getRestaurantId();
            } else if (!restaurantId.equals(listing.getRestaurantId())) {
                throw ApiException.conflict("MIXED_RESTAURANT_CART",
                        "All items in an order must belong to the same restaurant.");
            }
            listings.put(listingId, listing);
        }

        // Validate stock; report the first offending listing.
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            FoodListing listing = listings.get(entry.getKey());
            if (listing.getQuantityAvailable() == null || listing.getQuantityAvailable() < entry.getValue()) {
                throw ApiException.conflict("INSUFFICIENT_STOCK",
                        "Not enough stock for one or more items.",
                        List.of(FieldDetail.builder()
                                .field("listingId")
                                .issue("insufficient stock")
                                .listingId(String.valueOf(entry.getKey()))
                                .build()));
            }
        }

        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Restaurant not found."));

        // Snapshot lines, compute total, decrement stock.
        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            FoodListing listing = listings.get(entry.getKey());
            int qty = entry.getValue();
            BigDecimal unitPrice = listing.getDiscountedPrice();
            total = total.add(unitPrice.multiply(BigDecimal.valueOf(qty)));

            orderItems.add(OrderItem.builder()
                    .listingId(listing.getId())
                    .title(listing.getTitle())
                    .imageUrl(listing.getImageUrl())
                    .unitPrice(unitPrice)
                    .quantity(qty)
                    .co2SavedKg(listing.getCo2SavedKg())
                    .build());

            listing.setQuantityAvailable(listing.getQuantityAvailable() - qty);
            listing.syncStatusWithStock();
            listingRepository.save(listing);
        }

        Instant now = Instant.now();
        Order order = Order.builder()
                .customerId(customerId)
                .customerName(customer.getFullName())
                .restaurantId(restaurant.getId())
                .restaurantName(restaurant.getName())
                .items(orderItems)
                .total(total)
                .status(OrderStatus.pending)
                .statusHistory(new ArrayList<>(List.of(
                        OrderStatusEvent.builder().status(OrderStatus.pending).at(now).build())))
                .pickupTime(request.getPickupTime())
                .build();
        order = orderRepository.save(order);

        OrderDto dto = orderMapper.toDto(order);
        // Notify the owner (new_order) and push order:new to the restaurant room.
        realtimeService.toRestaurant(restaurant.getId(), "order:new", dto);
        notificationService.createAndEmit(restaurant.getOwnerId(), NotificationType.new_order,
                "New order", "New order from " + customer.getFullName() + ".", order.getId());
        return dto;
    }

    @Transactional(readOnly = true)
    public PageEnvelope<OrderDto> listForCustomer(Long customerId, String status, int page, int pageSize) {
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        OrderStatus filter = parseStatus(status);
        Page<Order> results = (filter == null)
                ? orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable)
                : orderRepository.findByCustomerIdAndStatusOrderByCreatedAtDesc(customerId, filter, pageable);
        return PageEnvelope.from(results, orderMapper::toDto);
    }

    @Transactional(readOnly = true)
    public OrderDto getForCustomer(Long customerId, Long orderId) {
        Order order = requireOrder(orderId);
        if (!order.getCustomerId().equals(customerId)) {
            throw ApiException.notResourceOwner();
        }
        return orderMapper.toDto(order);
    }

    @Transactional
    public OrderDto cancel(Long customerId, Long orderId) {
        Order order = requireOrder(orderId);
        if (!order.getCustomerId().equals(customerId)) {
            throw ApiException.notResourceOwner();
        }
        if (order.getStatus() != OrderStatus.pending) {
            throw ApiException.illegalTransition("Only pending orders can be cancelled.");
        }
        restock(order);
        order.transitionTo(OrderStatus.cancelled, Instant.now());
        order = orderRepository.save(order);

        emitUpdated(order);
        notifyCustomer(order);
        return orderMapper.toDto(order);
    }

    // ===================== Owner =====================

    @Transactional(readOnly = true)
    public PageEnvelope<OrderDto> listForOwner(Long ownerId, String status, int page, int pageSize) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        OrderStatus filter = parseStatus(status);
        Page<Order> results = (filter == null)
                ? orderRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurant.getId(), pageable)
                : orderRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc(restaurant.getId(), filter, pageable);
        return PageEnvelope.from(results, orderMapper::toDto);
    }

    @Transactional(readOnly = true)
    public OrderDto getForOwner(Long ownerId, Long orderId) {
        return orderMapper.toDto(requireOwnedOrder(ownerId, orderId));
    }

    @Transactional
    public OrderDto accept(Long ownerId, Long orderId) {
        return applyOwnerTransition(ownerId, orderId, OrderStatus.accepted, false);
    }

    @Transactional
    public OrderDto reject(Long ownerId, Long orderId) {
        return applyOwnerTransition(ownerId, orderId, OrderStatus.rejected, true);
    }

    @Transactional
    public OrderDto advance(Long ownerId, Long orderId, String targetStatus) {
        OrderStatus target = parseStatus(targetStatus);
        if (target == null) {
            throw ApiException.validation("A valid target status is required.", null);
        }
        // Only forward lifecycle transitions are allowed via this endpoint.
        if (target != OrderStatus.preparing && target != OrderStatus.ready && target != OrderStatus.completed) {
            throw ApiException.illegalTransition("Status " + target + " cannot be set via this endpoint.");
        }
        return applyOwnerTransition(ownerId, orderId, target, false);
    }

    // ===================== helpers =====================

    private OrderDto applyOwnerTransition(Long ownerId, Long orderId, OrderStatus target, boolean restock) {
        Order order = requireOwnedOrder(ownerId, orderId);
        if (!order.getStatus().canTransitionTo(target)) {
            throw ApiException.illegalTransition(
                    "Cannot transition order from " + order.getStatus() + " to " + target + ".");
        }
        if (restock) {
            restock(order);
        }
        order.transitionTo(target, Instant.now());
        order = orderRepository.save(order);

        emitUpdated(order);
        notifyCustomer(order);
        return orderMapper.toDto(order);
    }

    private Order requireOrder(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found."));
    }

    private Order requireOwnedOrder(Long ownerId, Long orderId) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        Order order = requireOrder(orderId);
        if (!order.getRestaurantId().equals(restaurant.getId())) {
            throw ApiException.notResourceOwner();
        }
        return order;
    }

    /** Return item quantities to stock (on reject/cancel). */
    private void restock(Order order) {
        for (OrderItem item : order.getItems()) {
            listingRepository.findByIdForUpdate(item.getListingId()).ifPresent(listing -> {
                listing.setQuantityAvailable(listing.getQuantityAvailable() + item.getQuantity());
                listing.syncStatusWithStock();
                listingRepository.save(listing);
            });
        }
    }

    /** order:updated → both the customer and the restaurant rooms (§7.3). */
    private void emitUpdated(Order order) {
        OrderDto dto = orderMapper.toDto(order);
        realtimeService.toUser(order.getCustomerId(), "order:updated", dto);
        realtimeService.toRestaurant(order.getRestaurantId(), "order:updated", dto);
    }

    /** Persist + emit an order_update notification to the customer. */
    private void notifyCustomer(Order order) {
        notificationService.createAndEmit(order.getCustomerId(), NotificationType.order_update,
                "Order update: " + order.getRestaurantName(),
                "Your order is now \"" + statusDisplay(order.getStatus()) + "\".",
                order.getId());
    }

    private OrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim());
        } catch (IllegalArgumentException ex) {
            throw ApiException.validation("Invalid order status.", null);
        }
    }

    private String statusDisplay(OrderStatus status) {
        return switch (status) {
            case pending -> "Pending";
            case accepted -> "Accepted";
            case rejected -> "Rejected";
            case preparing -> "Preparing";
            case ready -> "Ready for pickup";
            case completed -> "Completed";
            case cancelled -> "Cancelled";
        };
    }
}
