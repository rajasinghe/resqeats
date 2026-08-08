package com.ffms.resqeats.marketplace.web;

import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope.FieldDetail;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Domain exception for the spec ("marketplace") API surface. Carries the exact
 * HTTP status, stable machine {@code code} (§10) and user-safe message that the
 * {@link MarketplaceExceptionHandler} renders into the spec error envelope.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final transient List<FieldDetail> details;

    public ApiException(HttpStatus status, String code, String message, List<FieldDetail> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null);
    }

    // ---- Common factories (§10 error codes) ----

    public static ApiException validation(String message, List<FieldDetail> details) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, details);
    }

    public static ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                "Authentication is required.");
    }

    public static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "Invalid email or password.");
    }

    public static ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                "Your session could not be refreshed. Please log in again.");
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "You do not have permission to perform this action.");
    }

    public static ApiException notResourceOwner() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_RESOURCE_OWNER",
                "You do not have access to this resource.");
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN",
                "An account with this email already exists.");
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    public static ApiException conflict(String code, String message, List<FieldDetail> details) {
        return new ApiException(HttpStatus.CONFLICT, code, message, details);
    }

    public static ApiException illegalTransition(String message) {
        return new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION", message);
    }

    public static ApiException invalidPrice(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PRICE", message);
    }

    public static ApiException fileTooLarge() {
        return new ApiException(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE",
                "The file exceeds the 5 MB limit.");
    }

    public static ApiException unsupportedMediaType() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Only image files (JPEG, PNG, WebP) are allowed.");
    }
}
