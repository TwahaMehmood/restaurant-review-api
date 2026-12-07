package com.toptal.restaurants.api.restaurant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;

public record RestaurantUpsertRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 2048) String previewImageUrl,
        @NotBlank @Size(max = 10000) String description,
        Double latitude,
        Double longitude,
        @Size(max = 500) String address) {

    @JsonIgnore
    @AssertTrue(message = "must be an absolute HTTPS URL.")
    public boolean isPreviewImageUrlSecure() {
        if (previewImageUrl == null || previewImageUrl.isBlank()) {
            return true;
        }
        return isSecurePreviewImageUrl(previewImageUrl);
    }

    static boolean isSecurePreviewImageUrl(String previewImageUrl) {
        try {
            URI uri = URI.create(previewImageUrl.trim());
            return uri.isAbsolute()
                    && "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
