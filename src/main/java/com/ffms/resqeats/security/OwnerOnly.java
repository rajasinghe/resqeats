package com.ffms.resqeats.security;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.*;

/**
 * Restricts a controller or handler to restaurant owners
 * ({@code role=owner} at registration, {@link com.ffms.resqeats.user.enums.UserRole#MERCHANT_USER}).
 *
 * <p>Owner endpoints are scoped by {@code Restaurant.ownerId}, so the handler
 * must still match the resource against the caller's id — this annotation only
 * establishes that the caller is an owner at all.</p>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasRole('MERCHANT_USER')")
public @interface OwnerOnly {
}
