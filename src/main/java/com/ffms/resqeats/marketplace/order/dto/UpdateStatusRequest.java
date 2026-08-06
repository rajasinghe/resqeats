package com.ffms.resqeats.marketplace.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Owner status-advance payload per BACKEND_SPEC.md §6.7: {@code { "status": "preparing" }}.
 */
@Data
public class UpdateStatusRequest {

    @NotBlank(message = "required")
    private String status;
}
