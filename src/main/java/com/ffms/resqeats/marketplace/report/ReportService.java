package com.ffms.resqeats.marketplace.report;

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
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

/**
 * Owner sales &amp; impact report per BACKEND_SPEC.md §6.8.
 *
 * <p>Revenue recognition uses the current-UI default (D2): orders in
 * {@code accepted/preparing/ready/completed} count toward revenue and impact.</p>
 *
 * <p>All aggregation happens in SQL — see the report queries on
 * {@link MktOrderRepository}. This service validates input, calls them, and maps
 * rows to the response shape.</p>
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final MktOrderRepository orderRepository;
    private final RestaurantService restaurantService;

    /** Enum names as stored in the status column (EnumType.STRING). */
    private static final Set<String> REVENUE_STATUS_NAMES = OrderStatus.REVENUE_STATUSES.stream()
            .map(Enum::name)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    @Transactional(readOnly = true)
    public SalesReportDto salesReport(Long ownerId, String from, String to) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        Long restaurantId = restaurant.getId();
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");

        var totals = orderRepository.salesTotals(restaurantId, REVENUE_STATUS_NAMES, fromDate, toDate);
        var impact = orderRepository.impactTotals(restaurantId, REVENUE_STATUS_NAMES, fromDate, toDate);

        List<SalesReportDto.DailyRevenue> dailyRevenue =
                orderRepository.dailyRevenue(restaurantId, REVENUE_STATUS_NAMES, fromDate, toDate).stream()
                        .map(row -> SalesReportDto.DailyRevenue.builder()
                                .date(row.getDay().toString())
                                .revenue(money(row.getRevenue()))
                                .orders(row.getOrders())
                                .build())
                        .toList();

        List<SalesReportDto.TopItem> topItems =
                orderRepository.topItems(restaurantId, REVENUE_STATUS_NAMES, fromDate, toDate).stream()
                        .map(row -> SalesReportDto.TopItem.builder()
                                .title(row.getTitle())
                                .quantitySold(row.getQuantitySold())
                                .revenue(money(row.getRevenue()))
                                .build())
                        .toList();

        long totalOrders = totals.getTotalOrders();
        BigDecimal totalRevenue = nz(totals.getTotalRevenue());

        // Guard the divide: a restaurant with no qualifying orders reports 0.00,
        // not an ArithmeticException.
        BigDecimal averageOrderValue = totalOrders == 0
                ? BigDecimal.ZERO.setScale(2)
                : totalRevenue.divide(BigDecimal.valueOf(totalOrders), 2, RoundingMode.HALF_UP);

        return SalesReportDto.builder()
                .totalRevenue(money(totalRevenue))
                .totalOrders(totalOrders)
                .completedOrders(totals.getCompletedOrders())
                .mealsRescued(impact.getMealsRescued())
                .co2SavedKg(nz(impact.getCo2SavedKg()).setScale(1, RoundingMode.HALF_UP))
                .averageOrderValue(averageOrderValue)
                .dailyRevenue(dailyRevenue)
                .topItems(topItems)
                .build();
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
        return nz(v).setScale(2, RoundingMode.HALF_UP);
    }
}
