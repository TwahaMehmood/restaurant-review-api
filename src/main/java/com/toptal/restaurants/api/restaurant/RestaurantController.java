package com.toptal.restaurants.api.restaurant;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.service.RestaurantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurants")
public class RestaurantController {

    private final RestaurantService restaurantService;

    public RestaurantController(RestaurantService restaurantService) {
        this.restaurantService = restaurantService;
    }

    @GetMapping
    public PageResponse<RestaurantResponse> list(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double radiusMiles,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return restaurantService.list(title, latitude, longitude, radiusMiles, page, size);
    }

    @GetMapping("/{id}")
    public RestaurantResponse get(@PathVariable UUID id) {
        return restaurantService.get(id);
    }

    @PostMapping
    @Operation(summary = "Create a restaurant (owner only)")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.CREATED)
    public RestaurantResponse create(
            @Valid @RequestBody RestaurantUpsertRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return restaurantService.create(request, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a restaurant you own")
    @SecurityRequirement(name = "bearerAuth")
    public RestaurantResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody RestaurantUpsertRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return restaurantService.update(id, request, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/{id}")
    @Operation(
            summary = "Partially update a restaurant you own",
            description = "Only supplied fields are updated; omitted or null fields are unchanged. "
                    + "Update location with an address or both coordinates; an empty address clears the stored address.")
    @SecurityRequirement(name = "bearerAuth")
    public RestaurantResponse patch(
            @PathVariable UUID id,
            @Valid @RequestBody RestaurantPatchRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return restaurantService.patch(id, request, UUID.fromString(jwt.getSubject()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a restaurant you own")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        restaurantService.delete(id, UUID.fromString(jwt.getSubject()));
    }
}
