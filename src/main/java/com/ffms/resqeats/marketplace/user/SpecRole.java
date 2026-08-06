package com.ffms.resqeats.marketplace.user;

import com.ffms.resqeats.user.enums.UserRole;

/**
 * Maps between the spec's two-role model ({@code customer} | {@code owner},
 * BACKEND_SPEC.md §3.3) and the legacy {@link UserRole} enum used by the
 * security infrastructure.
 *
 * <ul>
 *   <li>{@code customer} ↔ {@link UserRole#CUSTOMER_USER}</li>
 *   <li>{@code owner}    ↔ {@link UserRole#MERCHANT_USER}</li>
 * </ul>
 */
public final class SpecRole {

    public static final String CUSTOMER = "customer";
    public static final String OWNER = "owner";

    private SpecRole() {}

    /** Spec role string for a legacy {@link UserRole}, or null if it is neither customer nor owner. */
    public static String fromUserRole(UserRole role) {
        if (role == null) {
            return null;
        }
        return switch (role) {
            case CUSTOMER_USER -> CUSTOMER;
            case MERCHANT_USER -> OWNER;
            default -> null;
        };
    }

    /** Legacy {@link UserRole} for a spec role string. */
    public static UserRole toUserRole(String specRole) {
        if (specRole == null) {
            return null;
        }
        return switch (specRole.toLowerCase()) {
            case CUSTOMER -> UserRole.CUSTOMER_USER;
            case OWNER -> UserRole.MERCHANT_USER;
            default -> null;
        };
    }

    public static boolean isValid(String specRole) {
        return CUSTOMER.equalsIgnoreCase(specRole) || OWNER.equalsIgnoreCase(specRole);
    }
}
