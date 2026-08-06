package com.ffms.resqeats.marketplace.realtime;

/**
 * Room-name conventions per BACKEND_SPEC.md §7.2. Membership is derived entirely
 * from the authenticated identity — clients never join rooms manually.
 */
public final class Rooms {

    private Rooms() {}

    public static String user(Long userId) {
        return "user:" + userId;
    }

    public static String restaurant(Long restaurantId) {
        return "restaurant:" + restaurantId;
    }
}
