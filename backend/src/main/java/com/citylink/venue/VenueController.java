package com.citylink.venue;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import com.citylink.security.UserContext;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VenueController {
    private final VenueService venues;

    public VenueController(VenueService venues) {
        this.venues = venues;
    }

    @GetMapping("/api/venues/{id}")
    public ApiResponse<Dto.VenueView> detail(@PathVariable long id) {
        return ApiResponse.ok(venues.getVenue(id));
    }

    @GetMapping("/api/venues/nearby")
    public ApiResponse<Dto.PageResult<Dto.VenueView>> nearby(
            @RequestParam String cityCode,
            @RequestParam long categoryId,
            @RequestParam BigDecimal lng,
            @RequestParam BigDecimal lat,
            @RequestParam(defaultValue = "3000") double radius,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        List<Dto.VenueView> items = venues.nearby(cityCode, categoryId, lng, lat, radius, page, pageSize);
        return ApiResponse.ok(new Dto.PageResult<>(items, page, pageSize));
    }

    @GetMapping("/api/venues/search")
    public ApiResponse<Dto.PageResult<Dto.VenueView>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String cityCode,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResponse.ok(new Dto.PageResult<>(venues.search(keyword, cityCode, page, pageSize), page, pageSize));
    }

    @PostMapping("/api/admin/venues")
    public ApiResponse<Dto.VenueView> create(@RequestBody Dto.VenueCreateRequest request) {
        return ApiResponse.ok(venues.createVenue(request, UserContext.required().id()));
    }

    @PostMapping("/api/admin/venues/{id}/refresh-cache")
    public ApiResponse<Void> refresh(@PathVariable long id) {
        venues.refreshCache(id);
        return ApiResponse.ok(null);
    }
}
