package com.mopo.controller.api.v1;

import com.mopo.dto.WatchProviderDto;
import com.mopo.dto.api.ApiResponse;
import com.mopo.service.WatchProviderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/watch-providers")
@Tag(name = "Watch Providers", description = "Streaming availability and watch provider information")
public class WatchProviderApiController {

    private final WatchProviderService watchProviderService;

    public WatchProviderApiController(WatchProviderService watchProviderService) {
        this.watchProviderService = watchProviderService;
    }

    @GetMapping("/movie/{movieId}")
    @Operation(summary = "Get watch providers for a movie by country")
    public ResponseEntity<ApiResponse<List<WatchProviderDto>>> getMovieProviders(
            @PathVariable Long movieId,
            @RequestParam(defaultValue = "US") String country) {

        try {
            List<WatchProviderDto> providers = watchProviderService.getWatchProviders(movieId, country);
            return ResponseEntity.ok(ApiResponse.ok(providers));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("WATCH_PROVIDER_ERROR", e.getMessage())
            );
        }
    }

    @GetMapping("/countries")
    @Operation(summary = "List available countries for watch provider data")
    public ResponseEntity<ApiResponse<List<String>>> getAvailableCountries() {
        try {
            List<String> countries = watchProviderService.getAvailableCountries();
            return ResponseEntity.ok(ApiResponse.ok(countries));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("COUNTRIES_ERROR", e.getMessage())
            );
        }
    }
}
