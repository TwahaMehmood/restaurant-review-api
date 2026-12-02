package com.toptal.restaurants.service;

public class GeocodingException extends RuntimeException {

    public GeocodingException(String message, Throwable cause) {
        super(message, cause);
    }
}
