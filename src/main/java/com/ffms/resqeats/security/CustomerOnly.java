package com.ffms.resqeats.security;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.*;

/**
 * Restricts a controller or handler to customers
 * ({@code role=customer} at registration, {@link com.ffms.resqeats.user.enums.UserRole#CUSTOMER_USER}).
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasRole('CUSTOMER_USER')")
public @interface CustomerOnly {
}
