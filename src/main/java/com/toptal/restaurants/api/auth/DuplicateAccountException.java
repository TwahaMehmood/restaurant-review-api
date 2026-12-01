package com.toptal.restaurants.api.auth;

public class DuplicateAccountException extends RuntimeException {

    public DuplicateAccountException() {
        super("An account with this email already exists.");
    }
}
