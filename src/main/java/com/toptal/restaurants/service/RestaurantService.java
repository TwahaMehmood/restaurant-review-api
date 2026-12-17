package com.toptal.restaurants.service;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.api.restaurant.RestaurantPatchRequest;
import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.api.restaurant.RestaurantUpsertRequest;
import com.toptal.restaurants.domain.AuditAction;
import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

    private static final double METERS_PER_MILE = 1609.344;
    private static final double MAX_RADIUS_MILES = 1000;

    private final RestaurantRepository restaurantRepository;
    private final UserAccountRepository userAccountRepository;
    private final CoordinateResolver coordinateResolver;
    private final RestaurantResponseMapper restaurantResponseMapper;
    private final AuditService auditService;

    public RestaurantService(
            RestaurantRepository restaurantRepository,
            UserAccountRepository userAccountRepository,
            CoordinateResolver coordinateResolver,
            RestaurantResponseMapper restaurantResponseMapper,
            AuditService auditService) {
        this.restaurantRepository = restaurantRepository;
        this.userAccountRepository = userAccountRepository;
        this.coordinateResolver = coordinateResolver;
        this.restaurantResponseMapper = restaurantResponseMapper;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<RestaurantResponse> list(
            String title,
            Double latitude,
            Double longitude,
            Double radiusMiles,
            int page,
            int size) {
        String normalizedTitle = title == null || title.isBlank() ? null : title.trim();
        boolean hasLocationFilter = latitude != null || longitude != null || radiusMiles != null;

        Page<Restaurant> restaurants;
        if (hasLocationFilter) {
            validateLocationFilter(latitude, longitude, radiusMiles);
            Pageable pageable = Pagination.unsorted(page, size);
            restaurants = normalizedTitle == null
                    ? restaurantRepository.findWithinRadius(
                            latitude,
                            longitude,
                            radiusMiles * METERS_PER_MILE,
                            pageable)
                    : restaurantRepository.findWithinRadiusAndTitle(
                            titlePattern(normalizedTitle),
                            latitude,
                            longitude,
                            radiusMiles * METERS_PER_MILE,
                            pageable);
        } else {
            Pageable pageable = Pagination.unsorted(page, size);
            restaurants = normalizedTitle == null
                    ? restaurantRepository.findAll(Pagination.pageable(page, size))
                    : restaurantRepository.findByTitlePattern(titlePattern(normalizedTitle), pageable);
        }
        Map<UUID, RestaurantResponse> responses = restaurantResponseMapper.map(restaurants.getContent());
        return PageResponse.from(restaurants.map(restaurant -> responses.get(restaurant.getId())));
    }

    @Transactional(readOnly = true)
    public RestaurantResponse get(UUID id) {
        Restaurant restaurant = findRestaurant(id);
        return restaurantResponseMapper.map(List.of(restaurant)).get(restaurant.getId());
    }

    @Transactional
    public RestaurantResponse create(RestaurantUpsertRequest request, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Coordinates coordinates = coordinateResolver.resolve(
                request.latitude(), request.longitude(), request.address());
        Restaurant restaurant = new Restaurant(
                owner,
                request.title().trim(),
                request.previewImageUrl().trim(),
                coordinates.latitude(),
                coordinates.longitude(),
                request.description().trim(),
                normalizeAddress(request.address()));
        Restaurant savedRestaurant = restaurantRepository.saveAndFlush(restaurant);
        auditService.record(owner.getId(), AuditAction.RESTAURANT_CREATED, "RESTAURANT", savedRestaurant.getId());
        return restaurantResponseMapper.map(List.of(savedRestaurant)).get(savedRestaurant.getId());
    }

    @Transactional
    public RestaurantResponse update(UUID id, RestaurantUpsertRequest request, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Restaurant restaurant = restaurantRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        Coordinates coordinates = coordinateResolver.resolve(
                request.latitude(), request.longitude(), request.address());
        restaurant.updateDetails(
                request.title().trim(),
                request.previewImageUrl().trim(),
                coordinates.latitude(),
                coordinates.longitude(),
                request.description().trim(),
                normalizeAddress(request.address()));
        Restaurant savedRestaurant = restaurantRepository.saveAndFlush(restaurant);
        auditService.record(owner.getId(), AuditAction.RESTAURANT_UPDATED, "RESTAURANT", savedRestaurant.getId());
        return restaurantResponseMapper.map(List.of(savedRestaurant)).get(savedRestaurant.getId());
    }

    @Transactional
    public RestaurantResponse patch(UUID id, RestaurantPatchRequest request, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Restaurant restaurant = restaurantRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        if (!request.hasUpdates()) {
            throw new InvalidRequestException("At least one field must be supplied.");
        }

        double latitude = restaurant.getLatitude();
        double longitude = restaurant.getLongitude();
        String address = restaurant.getAddress();
        boolean hasCoordinates = request.latitude() != null || request.longitude() != null;
        if (hasCoordinates || request.address() != null) {
            if (request.address() != null && request.address().isBlank() && !hasCoordinates) {
                address = null;
            } else {
                Coordinates coordinates =
                        coordinateResolver.resolve(request.latitude(), request.longitude(), request.address());
                latitude = coordinates.latitude();
                longitude = coordinates.longitude();
                address = normalizeAddress(request.address());
            }
        }

        restaurant.updateDetails(
                request.title() == null ? restaurant.getTitle() : request.title().trim(),
                request.previewImageUrl() == null
                        ? restaurant.getPreviewImageUrl()
                        : request.previewImageUrl().trim(),
                latitude,
                longitude,
                request.description() == null ? restaurant.getDescription() : request.description().trim(),
                address);
        Restaurant savedRestaurant = restaurantRepository.saveAndFlush(restaurant);
        auditService.record(owner.getId(), AuditAction.RESTAURANT_UPDATED, "RESTAURANT", savedRestaurant.getId());
        return restaurantResponseMapper.map(List.of(savedRestaurant)).get(savedRestaurant.getId());
    }

    @Transactional
    public void delete(UUID id, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Restaurant restaurant = restaurantRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        auditService.record(owner.getId(), AuditAction.RESTAURANT_DELETED, "RESTAURANT", restaurant.getId());
        restaurantRepository.delete(restaurant);
    }

    private Restaurant findRestaurant(UUID id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
    }

    private UserAccount findOwner(UUID ownerId) {
        UserAccount owner = userAccountRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Owner account was not found."));
        if (owner.getRole() != UserRole.OWNER) {
            throw new AccessDeniedException("Only owner accounts can manage restaurants.");
        }
        return owner;
    }

    private String normalizeAddress(String address) {
        return address == null || address.isBlank() ? null : address.trim();
    }

    private String titlePattern(String title) {
        return "%"
                + title.replace("!", "!!").replace("%", "!%").replace("_", "!_")
                + "%";
    }

    private void validateLocationFilter(Double latitude, Double longitude, Double radiusMiles) {
        if (latitude == null || longitude == null || radiusMiles == null) {
            throw new InvalidRequestException(
                    "Latitude, longitude, and radiusMiles must be supplied together.");
        }
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
            throw new InvalidRequestException("Latitude must be between -90 and 90.");
        }
        if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new InvalidRequestException("Longitude must be between -180 and 180.");
        }
        if (!Double.isFinite(radiusMiles) || radiusMiles <= 0 || radiusMiles > MAX_RADIUS_MILES) {
            throw new InvalidRequestException(
                    "Radius must be greater than 0 and no more than " + (int) MAX_RADIUS_MILES + " miles.");
        }
    }
}
