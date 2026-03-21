package com.mopo.controller.api.v1;

import com.mopo.dto.BoxOfficePredictionDto;
import com.mopo.dto.api.ApiResponse;
import com.mopo.service.BoxOfficePredictionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/box-office-prediction")
@Tag(name = "Box Office Prediction", description = "AI-powered box office predictions for B2B studios")
public class BoxOfficePredictionApiController {

    private final BoxOfficePredictionService boxOfficePredictionService;

    public BoxOfficePredictionApiController(BoxOfficePredictionService boxOfficePredictionService) {
        this.boxOfficePredictionService = boxOfficePredictionService;
    }

    @PostMapping("/predict")
    @Operation(summary = "Predict box office performance for a movie")
    public ResponseEntity<ApiResponse<BoxOfficePredictionDto>> predictBoxOffice(
            @RequestBody BoxOfficePredictionRequest request) {

        try {
            if (request.getMovieId() == null) {
                return ResponseEntity.badRequest().body(
                        ApiResponse.error("INVALID_REQUEST", "movieId is required")
                );
            }

            BoxOfficePredictionDto prediction = boxOfficePredictionService.predictBoxOffice(
                    request.getMovieId(),
                    request.getTargetMarkets(),
                    request.getMarketingBudget()
            );

            return ResponseEntity.ok(ApiResponse.ok(prediction, "Box office prediction generated"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("INVALID_MOVIE", e.getMessage())
            );
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("PREDICTION_ERROR", e.getMessage())
            );
        }
    }

    @GetMapping("/history/{movieId}")
    @Operation(summary = "Get historical predictions for a movie")
    public ResponseEntity<ApiResponse<List<BoxOfficePredictionDto>>> getPredictionHistory(
            @PathVariable Long movieId) {

        try {
            List<BoxOfficePredictionDto> history = boxOfficePredictionService.getPredictionHistory(movieId);
            return ResponseEntity.ok(ApiResponse.ok(history));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("HISTORY_ERROR", e.getMessage())
            );
        }
    }

    // Request DTO
    public static class BoxOfficePredictionRequest {
        private Long movieId;
        private List<String> targetMarkets;
        private Long marketingBudget;

        public Long getMovieId() {
            return movieId;
        }

        public void setMovieId(Long movieId) {
            this.movieId = movieId;
        }

        public List<String> getTargetMarkets() {
            return targetMarkets;
        }

        public void setTargetMarkets(List<String> targetMarkets) {
            this.targetMarkets = targetMarkets;
        }

        public Long getMarketingBudget() {
            return marketingBudget;
        }

        public void setMarketingBudget(Long marketingBudget) {
            this.marketingBudget = marketingBudget;
        }
    }
}
