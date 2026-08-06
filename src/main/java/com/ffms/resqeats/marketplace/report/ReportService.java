package com.ffms.resqeats.marketplace.report;

import com.ffms.resqeats.marketplace.order.entity.Order;
import com.ffms.resqeats.marketplace.order.entity.OrderItem;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import com.ffms.resqeats.marketplace.order.repository.MktOrderRepository;
import com.ffms.resqeats.marketplace.report.dto.SalesReportDto;
import com.ffms.resqeats.marketplace.restaurant.RestaurantService;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Owner sales & impact report per BACKEND_SPEC.md §6.8.
 *
 * <p>Revenue recognition uses the current-UI default (D2): orders in
 * {@code accepted/preparing/ready/completed} count toward revenue and impact.</p>
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final MktOrderRepository orderRepository;
    private final RestaurantService restaurantService;

    @Transactional(readOnly = true)
    public SalesReportDto salesReport(Long ownerId, String from, String to) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");

        List<Order> included = orderRepository.findByRestaurantId(restaurant.getId()).stream()
                .filter(o -> OrderStatus.REVENUE_STATUSES.contains(o.getStatus()))
                .filter(o -> withinRange(o, fromDate, toDate))
                .toList();

        BigDecimal totalRevenue = BigDecimal.ZERO;
        long mealsRescued = 0;
        BigDecimal co2 = BigDecimal.ZERO;
        long completedOrders = 0;

        // date (UTC) → [revenue, orderCount]
        Map<LocalDate, DayAgg> daily = new TreeMap<>();
        // item title → [quantitySold, revenue]
        Map<String, ItemAgg> items = new LinkedHashMap<>();

        for (Order order : included) {
            if (order.getStatus() == OrderStatus.completed) {
                completedOrders++;
            }
            totalRevenue = totalRevenue.add(nz(order.getTotal()));

            LocalDate day = order.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            DayAgg dayAgg = daily.computeIfAbsent(day, d -> new DayAgg());
            dayAgg.revenue = dayAgg.revenue.add(nz(order.getTotal()));
            dayAgg.orders++;

            for (OrderItem item : order.getItems()) {
                int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                mealsRescued += qty;
                if (item.getCo2SavedKg() != null) {
                    co2 = co2.add(item.getCo2SavedKg().multiply(BigDecimal.valueOf(qty)));
                }
                ItemAgg itemAgg = items.computeIfAbsent(item.getTitle(), t -> new ItemAgg());
                itemAgg.quantitySold += qty;
                itemAgg.revenue = itemAgg.revenue.add(nz(item.getUnitPrice()).multiply(BigDecimal.valueOf(qty)));
            }
        }

        List<SalesReportDto.DailyRevenue> dailyRevenue = new ArrayList<>();
        daily.forEach((date, agg) -> dailyRevenue.add(SalesReportDto.DailyRevenue.builder()
                .date(date.toString())
                .revenue(money(agg.revenue))
                .orders(agg.orders)
                .build()));

        List<SalesReportDto.TopItem> topItems = items.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, ItemAgg> e) -> e.getValue().quantitySold).reversed())
                .limit(5)
                .map(e -> SalesReportDto.TopItem.builder()
                        .title(e.getKey())
                        .quantitySold(e.getValue().quantitySold)
                        .revenue(money(e.getValue().revenue))
                        .build())
                .toList();

        BigDecimal averageOrderValue = included.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : totalRevenue.divide(BigDecimal.valueOf(included.size()), 2, RoundingMode.HALF_UP);

        return SalesReportDto.builder()
                .totalRevenue(money(totalRevenue))
                .totalOrders(included.size())
                .completedOrders(completedOrders)
                .mealsRescued(mealsRescued)
                .co2SavedKg(co2.setScale(1, RoundingMode.HALF_UP))
                .averageOrderValue(averageOrderValue)
                .dailyRevenue(dailyRevenue)
                .topItems(topItems)
                .build();
    }

    private boolean withinRange(Order order, LocalDate from, LocalDate to) {
        LocalDate day = order.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
        if (from != null && day.isBefore(from)) {
            return false;
        }
        return to == null || !day.isAfter(to);
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw ApiException.validation("Invalid date for '" + field + "' (expected YYYY-MM-DD).", null);
        }
    }

    private BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class DayAgg {
        private BigDecimal revenue = BigDecimal.ZERO;
        private long orders = 0;
    }

    private static final class ItemAgg {
        private long quantitySold = 0;
        private BigDecimal revenue = BigDecimal.ZERO;
    }
}
