package com.ffms.resqeats.user.enums;

/**
 * User roles. The application has exactly two kinds of account, matching the
 * {@code customer} | {@code owner} registration model in BACKEND_SPEC.md §3.3
 * (see {@link com.ffms.resqeats.marketplace.user.SpecRole}).
 *
 * <p>There is no hierarchy: the two roles are disjoint, and neither inherits
 * the other's permissions. A customer places orders; an owner manages the
 * restaurant they own. Enforcement is via {@code @CustomerOnly} /
 * {@code @OwnerOnly} on the controllers.</p>
 *
 * <p>Persisted as {@code EnumType.STRING} in {@code users.role}.</p>
 */
public enum UserRole {

    /** End customer: browses listings, places and cancels orders. */
    CUSTOMER_USER,

    /** Restaurant owner: manages their own listings, orders and reports. */
    MERCHANT_USER
}
