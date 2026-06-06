package com.citylink.analytics;

import com.citylink.common.ApiResponse;
import com.citylink.venue.VenueService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final VenueService venues;

    public AnalyticsController(VenueService venues) {
        this.venues = venues;
    }

    @GetMapping("/venues/{id}/uv")
    public ApiResponse<Map<String, Object>> uv(
            @PathVariable long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(Map.of("venueId", id, "date", date.toString(), "uv", venues.uv(id, date)));
    }

    @GetMapping("/hot-venues")
    public ApiResponse<List<String>> hot(@RequestParam String cityCode) {
        return ApiResponse.ok(venues.hotVenueIds(cityCode));
    }
}
