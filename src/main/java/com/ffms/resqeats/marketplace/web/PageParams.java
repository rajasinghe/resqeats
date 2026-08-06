package com.ffms.resqeats.marketplace.web;

/**
 * Shared pagination-parameter normalization per BACKEND_SPEC.md §3.5
 * (page defaults to 1, pageSize to 20, max 100).
 */
public final class PageParams {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private PageParams() {}

    public static int page(Integer page) {
        return (page == null || page < 1) ? DEFAULT_PAGE : page;
    }

    public static int pageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
