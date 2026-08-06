package com.ffms.resqeats.marketplace.web.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Spec pagination envelope per BACKEND_SPEC.md §3.5:
 * <pre>{ "data": [ ... ], "pagination": { page, pageSize, total, totalPages } }</pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageEnvelope<T> {

    private List<T> data;
    private Pagination pagination;

    public static <E, T> PageEnvelope<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageEnvelope<>(
                page.getContent().stream().map(mapper).toList(),
                new Pagination(
                        page.getNumber() + 1, // spec is 1-indexed
                        page.getSize(),
                        page.getTotalElements(),
                        page.getTotalPages()
                )
        );
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Pagination {
        private int page;
        private int pageSize;
        private long total;
        private int totalPages;
    }
}
