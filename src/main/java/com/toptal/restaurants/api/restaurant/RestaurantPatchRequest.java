package com.toptal.restaurants.api.restaurant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import java.net.URI;

public record RestaurantPatchRequest(
        @Size(max = 200) String title,
        @Size(max = 2048) String previewImageUrl,
        @Size(max = 10000) String description,
        Double latitude,
        Double longitude,
        @Size(max = 500) String address) {

    @JsonIgnore
    @AssertTrue(message = "Title must be non-blank if provided.")
    public boolean isTitleValid() {
        return title == null || !title.isBlank();
    }

    @JsonIgnore
    @AssertTrue(message = "Description must be non-blank if provided.")
    public boolean isDescriptionValid() {
        return description == null || !description.isBlank();
    }

    @JsonIgnore
    @AssertTrue(message = "Address must be non-blank if provided.")
    public boolean isAddressValid() {
        return address == null || !address.isBlank();
    }

    @JsonIgnore
    public boolean hasUpdates() {
        return title != null
                || previewImageUrl != null
                || description != null
                || latitude != null
                || longitude != null
                || address != null;
    }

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
