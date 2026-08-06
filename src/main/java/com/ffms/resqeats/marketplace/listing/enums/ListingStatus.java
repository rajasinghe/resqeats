package com.ffms.resqeats.marketplace.listing.enums;

/**
 * Listing lifecycle status per BACKEND_SPEC.md §4.3.
 *
 * <p>Constants are intentionally lowercase so Jackson serializes them verbatim
 * ("active" / "sold_out" / "archived") to match the frontend contract without
 * custom converters.</p>
 */
public enum ListingStatus {
    active,
    sold_out,
    archived
}
