package com.toptal.restaurants.service;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class NominatimGeocoder implements Geocoder {

    private static final long MINIMUM_REQUEST_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final RestClient restClient;
    private long lastRequestNanos;

    public NominatimGeocoder(
            @Value("${geocoding.nominatim.base-url}") String baseUrl,
            @Value("${geocoding.nominatim.user-agent}") String userAgent) {
        var httpClient = java.net.http.HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader("User-Agent", userAgent)
                .build();
    }

    @Override
    public Coordinates geocode(String address) {
        acquireRateLimitSlot();
        try {
            List<NominatimResult> results = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search")
                            .queryParam("q", address)
                            .queryParam("format", "jsonv2")
                            .queryParam("limit", 1)
                            .build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (results == null || results.isEmpty()) {
                throw new AddressNotFoundException("No coordinates were found for the supplied address.");
            }
            NominatimResult first = results.getFirst();
            if (first.lat() == null || first.lon() == null) {
                throw new GeocodingException(
                        "Address lookup returned an incomplete result.",
                        new IllegalStateException("Latitude or longitude was missing."));
            }
            return new Coordinates(Double.parseDouble(first.lat()), Double.parseDouble(first.lon()));
        } catch (AddressNotFoundException | GeocodingException exception) {
            throw exception;
        } catch (RestClientException | NumberFormatException exception) {
            throw new GeocodingException("Address lookup failed.", exception);
        }
    }

    private synchronized void acquireRateLimitSlot() {
        if (lastRequestNanos != 0) {
            long elapsed = System.nanoTime() - lastRequestNanos;
            long remaining = MINIMUM_REQUEST_INTERVAL_NANOS - elapsed;
            if (remaining > 0) {
                try {
                    TimeUnit.NANOSECONDS.sleep(remaining);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new GeocodingException("Address lookup was interrupted.", exception);
                }
            }
        }
        lastRequestNanos = System.nanoTime();
    }

    private record NominatimResult(String lat, String lon) {
    }
}
