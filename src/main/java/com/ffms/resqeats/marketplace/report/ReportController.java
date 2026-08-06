package com.ffms.resqeats.marketplace.report;

import com.ffms.resqeats.marketplace.report.dto.SalesReportDto;
import com.ffms.resqeats.security.CurrentUser;
import com.ffms.resqeats.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner reports per BACKEND_SPEC.md §6.8.
 */
@RestController
@RequestMapping("/owner/reports")
@RequiredArgsConstructor
@PreAuthorize("principal.role == 'MERCHANT_USER'")
@Tag(name = "Reports (owner)", description = "Sales & impact reporting")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/sales")
    @Operation(summary = "Aggregated sales & impact report (optional from/to)")
    public ResponseEntity<SalesReportDto> sales(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(reportService.salesReport(currentUser.getId(), from, to));
    }
}
