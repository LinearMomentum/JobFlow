package com.jobflow.common.web;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageResponse<T>(List<T> items, int page, int pageSize, long total, int totalPages) {

    public PageResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> PageResponse<T> of(List<T> items, int page, int pageSize, long total) {
        int totalPages = pageSize > 0 ? (int) Math.ceil((double) total / pageSize) : 0;
        return new PageResponse<>(items, page, pageSize, total, totalPages);
    }

    public static <T> PageResponse<T> from(Page<T> page) {
        return of(page.getContent(), page.getNumber() + 1, page.getSize(), page.getTotalElements());
    }
}
