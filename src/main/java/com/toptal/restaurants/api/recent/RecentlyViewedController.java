package com.toptal.restaurants.api.recent;

import com.toptal.restaurants.service.RecentlyViewedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class RecentlyViewedController {

    private final RecentlyViewedService recentlyViewedService;

    public RecentlyViewedController(RecentlyViewedService recentlyViewedService) {
        this.recentlyViewedService = recentlyViewedService;
    }

    @PostMapping("/restaurants/{restaurantId}/views")
    @Operation(summary = "Record a restaurant view (reviewer only)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordView(
            @PathVariable UUID restaurantId,
            @AuthenticationPrincipal Jwt jwt) {
        recentlyViewedService.recordView(restaurantId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/me/recently-viewed")
    @Operation(summary = "List the ten most recently viewed restaurants")
    public List<RecentlyViewedResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return recentlyViewedService.list(UUID.fromString(jwt.getSubject()));
    }
}
