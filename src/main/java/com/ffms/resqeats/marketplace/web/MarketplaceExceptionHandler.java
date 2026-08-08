package com.ffms.resqeats.marketplace.web;

import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope;
import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope.FieldDetail;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/**
 * Exception handler scoped to the spec ("marketplace") API surface. Produces the
 * exact error envelope from BACKEND_SPEC.md §3.6 with the stable codes in §10.
 *
 * <p>Package-scoped and higher precedence than the legacy {@code GlobalExceptionHandler}
 * so marketplace controllers get spec-shaped errors while legacy endpoints are untouched.</p>
 */
@RestControllerAdvice(basePackages = "com.ffms.resqeats.marketplace")
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class MarketplaceExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorEnvelope> handleApi(ApiException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("API 5xx [{}]: {}", ex.getCode(), ex.getMessage(), ex);
        } else {
            log.debug("API {} [{}]: {}", ex.getStatus().value(), ex.getCode(), ex.getMessage());
        }
        return ResponseEntity.status(ex.getStatus())
                .body(ErrorEnvelope.of(ex.getCode(), ex.getMessage(), ex.getDetails()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorEnvelope> handleBeanValidation(MethodArgumentNotValidException ex) {
        List<FieldDetail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toDetail)
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorEnvelope.of("VALIDATION_ERROR", "Validation failed.", details));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorEnvelope> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorEnvelope.of("FORBIDDEN",
                        "You do not have permission to perform this action.", null));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorEnvelope> handleAuth(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorEnvelope.of("UNAUTHENTICATED", "Authentication is required.", null));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorEnvelope> handleTooLarge(
            org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(ErrorEnvelope.of("FILE_TOO_LARGE", "The file exceeds the 5 MB limit.", null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorEnvelope> handleUnexpected(Exception ex) {
        log.error("Unexpected error on marketplace API", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorEnvelope.of("INTERNAL_ERROR",
                        "An unexpected error occurred. Please try again later.", null));
    }

    private FieldDetail toDetail(FieldError fe) {
        return FieldDetail.builder()
                .field(fe.getField())
                .issue(fe.getDefaultMessage())
                .build();
    }
}
