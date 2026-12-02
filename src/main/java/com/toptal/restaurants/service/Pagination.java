package com.toptal.restaurants.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class Pagination {

    private static final int MAX_PAGE_SIZE = 100;

    private Pagination() {
    }

    static Pageable pageable(int page, int size) {
        validate(page, size);
        return PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
    }

    static Pageable unsorted(int page, int size) {
        validate(page, size);
        return PageRequest.of(page, size);
    }

    private static void validate(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("Page must be zero or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }
}
