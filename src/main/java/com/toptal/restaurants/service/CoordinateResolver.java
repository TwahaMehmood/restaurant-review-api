package com.toptal.restaurants.service;

import org.springframework.stereotype.Component;

@Component
public class CoordinateResolver {

    private final Geocoder geocoder;

    public CoordinateResolver(Geocoder geocoder) {
        this.geocoder = geocoder;
    }

    public Coordinates resolve(Double latitude, Double longitude, String address) {
        boolean hasLatitude = latitude != null;
        boolean hasLongitude = longitude != null;
        boolean hasAddress = address != null && !address.isBlank();

        if (hasLatitude != hasLongitude) {
            throw new InvalidRequestException("Latitude and longitude must be supplied together.");
        }
        if (hasLatitude && hasAddress) {
            throw new InvalidRequestException("Supply coordinates or an address, not both.");
        }
        if (hasAddress) {
            Coordinates coordinates = geocoder.geocode(address.trim());
            if (coordinates == null) {
                throw new GeocodingException(
                        "Address lookup returned no coordinates.",
                        new IllegalStateException("The geocoder returned no coordinates."));
            }
            try {
                validate(coordinates.latitude(), coordinates.longitude());
            } catch (InvalidRequestException exception) {
                throw new GeocodingException("Address lookup returned invalid coordinates.", exception);
            }
            return coordinates;
        }
        if (!hasLatitude) {
            throw new InvalidRequestException("Coordinates or an address must be supplied.");
        }
        validate(latitude, longitude);
        return new Coordinates(latitude, longitude);
    }

    public static void validate(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
            throw new InvalidRequestException("Latitude must be between -90 and 90.");
        }
        if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new InvalidRequestException("Longitude must be between -180 and 180.");
        }
    }
}
