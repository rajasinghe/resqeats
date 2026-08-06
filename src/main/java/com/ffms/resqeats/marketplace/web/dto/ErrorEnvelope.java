package com.ffms.resqeats.marketplace.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Spec error envelope per BACKEND_SPEC.md §3.6:
 * <pre>{ "error": { "code": "...", "message": "...", "details": [ ... ] } }</pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErrorEnvelope {

    private Body error;

    public static ErrorEnvelope of(String code, String message, List<FieldDetail> details) {
        return new ErrorEnvelope(new Body(code, message, details));
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Body {
        /** Stable UPPER_SNAKE_CASE machine code (§10). */
        private String code;
        /** Human-readable, user-safe message (surfaced directly by the frontend). */
        private String message;
        /** Optional field-level validation errors. */
        private List<FieldDetail> details;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FieldDetail {
        private String field;
        private String issue;
        /** Optional extra context, e.g. the offending listingId for INSUFFICIENT_STOCK. */
        private String listingId;
    }
}
