package com.toptal.restaurants.service;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.api.review.CreateReviewRequest;
import com.toptal.restaurants.api.review.ReviewResponse;
import com.toptal.restaurants.domain.AuditAction;
import com.toptal.restaurants.domain.RestaurantReview;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.RestaurantReviewRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private final RestaurantReviewRepository reviewRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditService auditService;

    public ReviewService(
            RestaurantReviewRepository reviewRepository,
            RestaurantRepository restaurantRepository,
            UserAccountRepository userAccountRepository,
            AuditService auditService) {
        this.reviewRepository = reviewRepository;
        this.restaurantRepository = restaurantRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> list(UUID restaurantId, int page, int size) {
        Page<RestaurantReview> reviews = restaurantId == null
                ? reviewRepository.findAll(Pagination.pageable(page, size))
                : reviewRepository.findByRestaurant_Id(restaurantId, Pagination.pageable(page, size));
        return PageResponse.from(reviews.map(ReviewResponse::from));
    }

    @Transactional
    public ReviewResponse create(CreateReviewRequest request, UUID reviewerId) {
        UserAccount reviewer = userAccountRepository.findById(reviewerId)
                .orElseThrow(() -> new ResourceNotFoundException("Reviewer account was not found."));
        if (reviewer.getRole() != UserRole.REVIEWER) {
            throw new AccessDeniedException("Only reviewer accounts can create reviews.");
        }

        var restaurant = restaurantRepository.findById(request.restaurantId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        if (reviewRepository.existsByRestaurant_IdAndReviewer_Id(restaurant.getId(), reviewer.getId())) {
            throw new DuplicateReviewException();
        }

        RestaurantReview review = new RestaurantReview(
                restaurant,
                reviewer,
                request.reviewText().trim(),
                request.rating());
        RestaurantReview savedReview;
        try {
            savedReview = reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateReviewViolation(exception)) {
                throw new DuplicateReviewException(exception);
            }
            throw exception;
        }
        auditService.record(reviewer.getId(), AuditAction.REVIEW_CREATED, "REVIEW", savedReview.getId());
        return ReviewResponse.from(savedReview);
    }

    private boolean isDuplicateReviewViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation) {
                return "reviews_restaurant_reviewer_unique".equals(violation.getConstraintName());
            }
            cause = cause.getCause();
        }
        return false;
    }
}
