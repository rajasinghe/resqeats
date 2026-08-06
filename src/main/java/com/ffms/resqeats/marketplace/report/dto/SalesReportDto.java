package com.ffms.resqeats.marketplace.report.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * Sales & impact report per BACKEND_SPEC.md §6.8 (exactly the frontend's SalesReport).
 */
@Data
@Builder
public class SalesReportDto {
    private BigDecimal totalRevenue;
    private long totalOrders;
    private long completedOrders;
    private long mealsRescued;
    private BigDecimal co2SavedKg;
    /** Convenience (BACKEND_ADDITIONS §4): totalRevenue / totalOrders. */
    private BigDecimal averageOrderValue;
    private List<DailyRevenue> dailyRevenue;
    private List<TopItem> topItems;

    @Data
    @Builder
    public static class DailyRevenue {
        private String date; // YYYY-MM-DD (UTC)
        private BigDecimal revenue;
        private long orders;
    }

    @Data
    @Builder
    public static class TopItem {
        private String title;
        private long quantitySold;
        private BigDecimal revenue;
    }
}
