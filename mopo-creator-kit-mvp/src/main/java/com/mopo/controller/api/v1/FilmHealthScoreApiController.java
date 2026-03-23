package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.service.FilmHealthScoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/film-health")
@Tag(name = "Film Health Score", description = "Composite film health scoring — MOPO's unique per-film metric")
public class FilmHealthScoreApiController {

    private final FilmHealthScoreService healthScoreService;

    public FilmHealthScoreApiController(FilmHealthScoreService healthScoreService) {
        this.healthScoreService = healthScoreService;
    }

    @GetMapping("/{movieId}")
    @Operation(summary = "Get Film Health Score", description = "Returns a composite 0-100 health score for a film combining audience buzz, piracy risk, box office trajectory, and content strength")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getHealthScore(@PathVariable Long movieId) {
        Map<String, Object> score = healthScoreService.calculateHealthScore(movieId);
        if (score.containsKey("error")) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(ApiResponse.ok(score));
    }
}
