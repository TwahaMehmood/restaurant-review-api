package com.toptal.restaurants.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "restaurants")
public class Restaurant {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserAccount owner;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "preview_image_url", nullable = false, columnDefinition = "TEXT")
    private String previewImageUrl;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(length = 500)
    private String address;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Restaurant() {
    }

    public Restaurant(
            UserAccount owner,
            String title,
            String previewImageUrl,
            double latitude,
            double longitude,
            String description,
            String address) {
        this.id = UUID.randomUUID();
        this.owner = owner;
        this.title = title;
        this.previewImageUrl = previewImageUrl;
        this.latitude = latitude;
        this.longitude = longitude;
        this.description = description;
        this.address = address;
    }

    public void updateDetails(
            String title,
            String previewImageUrl,
            double latitude,
            double longitude,
            String description,
            String address) {
        this.title = title;
        this.previewImageUrl = previewImageUrl;
        this.latitude = latitude;
        this.longitude = longitude;
        this.description = description;
        this.address = address;
    }

    @PrePersist
    void setCreatedAndUpdatedAt() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void setUpdatedAt() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UserAccount getOwner() {
        return owner;
    }

    public String getTitle() {
        return title;
    }

    public String getPreviewImageUrl() {
        return previewImageUrl;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public String getDescription() {
        return description;
    }

    public String getAddress() {
        return address;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
