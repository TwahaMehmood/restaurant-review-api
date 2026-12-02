package com.toptal.restaurants.service;

public class DuplicateReviewException extends RuntimeException {

    public DuplicateReviewException() {
        super("A reviewer can submit only one review per restaurant.");
    }

    public DuplicateReviewException(Throwable cause) {
        super("A reviewer can submit only one review per restaurant.", cause);
    }
}
