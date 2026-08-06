package com.ffms.resqeats.marketplace.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RefreshRequest {

    @NotBlank(message = "required")
    private String refreshToken;
}
