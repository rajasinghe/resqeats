package com.ffms.resqeats.marketplace.order.repository;

import com.ffms.resqeats.marketplace.order.entity.Order;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Repository for the spec Order aggregate. Named {@code MktOrderRepository} to
 * avoid a bean-name collision with the legacy {@code order.repository.OrderRepository}.
 */
@Repository
public interface MktOrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByRestaurantId(Long restaurantId);

    /**
     * A customer's orders, newest first, optionally narrowed to one status
     * ({@code :status} null means "any").
     */
    @Query("""
            SELECT o FROM MktOrder o
            WHERE o.customerId = :customerId
              AND (:status IS NULL OR o.status = :status)
            ORDER BY o.createdAt DESC
            """)
    Page<Order> findForCustomer(@Param("customerId") Long customerId,
                                @Param("status") OrderStatus status,
                                Pageable pageable);

    /** The restaurant's incoming orders, newest first, optionally by status. */
    @Query("""
            SELECT o FROM MktOrder o
            WHERE o.restaurantId = :restaurantId
              AND (:status IS NULL OR o.status = :status)
            ORDER BY o.createdAt DESC
            """)
    Page<Order> findForRestaurant(@Param("restaurantId") Long restaurantId,
                                  @Param("status") OrderStatus status,
                                  Pageable pageable);

    /**
     * How many order lines reference a listing. Deleting a listing that appears in
     * an order must archive rather than remove it (§6.5); this answers that without
     * loading the restaurant's whole order history.
     *
     * <p>{@code items} is an element collection, which JPQL can join into directly.
     * Count {@code i.listingId} rather than {@code i}: counting an embeddable makes
     * Hibernate emit a null-check across every one of its attributes, so a line with
     * a null {@code imageUrl} would not be counted.</p>
     */
    @Query("SELECT COUNT(i.listingId) FROM MktOrder o JOIN o.items i WHERE i.listingId = :listingId")
    long countOrderLinesForListing(@Param("listingId") Long listingId);

    // ==================== Sales report (BACKEND_SPEC.md §6.8) ====================
    //
    // These aggregate in the database rather than loading every order for the
    // restaurant into memory. Each takes the same optional YYYY-MM-DD window:
    // DATE(created_at) is compared in UTC, matching how the column is written.
    //
    // Note SUM() returns NULL over an empty set, so every total is COALESCEd —
    // a restaurant with no orders must report zeros, not null.

    /** Headline totals: revenue, order count, and how many reached completed. */
    @Query(value = """
            SELECT COALESCE(SUM(o.total), 0)                                   AS totalRevenue,
                   COUNT(*)                                                    AS totalOrders,
                   COALESCE(SUM(CASE WHEN o.status = 'completed' THEN 1 END), 0) AS completedOrders
            FROM mkt_order o
            WHERE o.restaurant_id = :restaurantId
              AND o.status IN (:statuses)
              AND (:fromDate IS NULL OR DATE(o.created_at) >= :fromDate)
              AND (:toDate IS NULL OR DATE(o.created_at) <= :toDate)
            """, nativeQuery = true)
    SalesTotals salesTotals(@Param("restaurantId") Long restaurantId,
                            @Param("statuses") Collection<String> statuses,
                            @Param("fromDate") LocalDate fromDate,
                            @Param("toDate") LocalDate toDate);

    /** Impact totals, summed over order lines. */
    @Query(value = """
            SELECT COALESCE(SUM(i.quantity), 0)                        AS mealsRescued,
                   COALESCE(SUM(i.co2_saved_kg * i.quantity), 0)       AS co2SavedKg
            FROM mkt_order o
            JOIN mkt_order_item i ON i.order_id = o.id
            WHERE o.restaurant_id = :restaurantId
              AND o.status IN (:statuses)
              AND (:fromDate IS NULL OR DATE(o.created_at) >= :fromDate)
              AND (:toDate IS NULL OR DATE(o.created_at) <= :toDate)
            """, nativeQuery = true)
    ImpactTotals impactTotals(@Param("restaurantId") Long restaurantId,
                              @Param("statuses") Collection<String> statuses,
                              @Param("fromDate") LocalDate fromDate,
                              @Param("toDate") LocalDate toDate);

    /** Revenue per UTC day, oldest first. */
    @Query(value = """
            SELECT DATE(o.created_at)        AS day,
                   COALESCE(SUM(o.total), 0) AS revenue,
                   COUNT(*)                  AS orders
            FROM mkt_order o
            WHERE o.restaurant_id = :restaurantId
              AND o.status IN (:statuses)
              AND (:fromDate IS NULL OR DATE(o.created_at) >= :fromDate)
              AND (:toDate IS NULL OR DATE(o.created_at) <= :toDate)
            GROUP BY DATE(o.created_at)
            ORDER BY day
            """, nativeQuery = true)
    List<DailyRevenueRow> dailyRevenue(@Param("restaurantId") Long restaurantId,
                                       @Param("statuses") Collection<String> statuses,
                                       @Param("fromDate") LocalDate fromDate,
                                       @Param("toDate") LocalDate toDate);

    /** Best sellers by units moved. Grouped on the snapshotted title, as before. */
    @Query(value = """
            SELECT i.title                                        AS title,
                   COALESCE(SUM(i.quantity), 0)                   AS quantitySold,
                   COALESCE(SUM(i.unit_price * i.quantity), 0)    AS revenue
            FROM mkt_order o
            JOIN mkt_order_item i ON i.order_id = o.id
            WHERE o.restaurant_id = :restaurantId
              AND o.status IN (:statuses)
              AND (:fromDate IS NULL OR DATE(o.created_at) >= :fromDate)
              AND (:toDate IS NULL OR DATE(o.created_at) <= :toDate)
            GROUP BY i.title
            ORDER BY quantitySold DESC
            LIMIT 5
            """, nativeQuery = true)
    List<TopItemRow> topItems(@Param("restaurantId") Long restaurantId,
                              @Param("statuses") Collection<String> statuses,
                              @Param("fromDate") LocalDate fromDate,
                              @Param("toDate") LocalDate toDate);

    /** Projection names must match the SQL column aliases above. */
    interface SalesTotals {
        BigDecimal getTotalRevenue();
        long getTotalOrders();
        long getCompletedOrders();
    }

    interface ImpactTotals {
        long getMealsRescued();
        BigDecimal getCo2SavedKg();
    }

    interface DailyRevenueRow {
        LocalDate getDay();
        BigDecimal getRevenue();
        long getOrders();
    }

    interface TopItemRow {
        String getTitle();
        long getQuantitySold();
        BigDecimal getRevenue();
    }
}
