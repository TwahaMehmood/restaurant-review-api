package com.toptal.restaurants.api.review;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

public record CreateReviewRequest(
        @NotNull UUID restaurantId,
        @NotBlank @Size(max = 5000) String reviewText,
        @NotNull @Min(1) @Max(5) @JsonDeserialize(using = IntegerRatingDeserializer.class) Integer rating) {

    private static final int MIN_NON_WHITESPACE_REVIEW_CHARACTERS = 10;

    @JsonIgnore
    @AssertTrue(message = "must contain at least 10 non-whitespace characters.")
    public boolean isReviewTextLongEnough() {
        return reviewText == null
                || reviewText.isBlank()
                || reviewText.codePoints()
                                .filter(codePoint ->
                                        !Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint))
                                .count()
                        >= MIN_NON_WHITESPACE_REVIEW_CHARACTERS;
    }
}
