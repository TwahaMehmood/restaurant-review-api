package com.toptal.restaurants.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;

public enum UserRole {
    REVIEWER,
    OWNER;

    @JsonCreator
    public static UserRole fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UserRole.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                "Invalid role '" + value + "'. Allowed values are: OWNER, REVIEWER"
            );
        }
    }

}
