package com.iiitbasar.placement.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** One page of a long list. `page` starts at 0. */
public record PageResponse<T>(
    List<T> items,
    int page,
    int size,
    long totalItems,
    int totalPages
) {

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> convert) {
        return new PageResponse<>(
            page.getContent().stream().map(convert).toList(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages()
        );
    }
}
