package com.toptal.restaurants.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "recently_viewed_restaurants",
        uniqueConstraints = @UniqueConstraint(
                name = "recently_viewed_restaurants_reviewer_restaurant_unique",
                columnNames = {"reviewer_id", "restaurant_id"}))
public class RecentlyViewedRestaurant {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private UserAccount reviewer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @Column(name = "viewed_at", nullable = false)
    private Instant viewedAt;

    protected RecentlyViewedRestaurant() {
    }

    public UUID getId() {
        return id;
    }

    public UserAccount getReviewer() {
        return reviewer;
    }

    public Restaurant getRestaurant() {
        return restaurant;
    }

    public Instant getViewedAt() {
        return viewedAt;
    }
}
