package com.toptal.restaurants.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reviews")
public class RestaurantReview {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private UserAccount reviewer;

    @Column(name = "review_text", nullable = false, length = 5000)
    private String reviewText;

    @Column(nullable = false)
    private short rating;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RestaurantReview() {
    }

    public RestaurantReview(Restaurant restaurant, UserAccount reviewer, String reviewText, int rating) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5.");
        }
        this.id = UUID.randomUUID();
        this.restaurant = restaurant;
        this.reviewer = reviewer;
        this.reviewText = reviewText;
        this.rating = (short) rating;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Restaurant getRestaurant() {
        return restaurant;
    }

    public UserAccount getReviewer() {
        return reviewer;
    }

    public String getReviewText() {
        return reviewText;
    }

    public short getRating() {
        return rating;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
