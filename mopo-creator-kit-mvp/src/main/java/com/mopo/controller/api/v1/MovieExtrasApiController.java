package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.MovieQuote;
import com.mopo.entity.MovieTrivia;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieExtrasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * IMDb small additions (Dec 4): per-movie trivia ("Did you know"),
 * quotes (punch dialogues), and the box office & awards strip.
 * Reads are public; submissions need a signed-in user and start
 * unapproved — an admin approves them before they appear.
 */
@RestController
@RequestMapping("/api/v1/movies/{movieId}")
@Tag(name = "Movie extras", description = "Trivia, quotes, and box office for a movie")
public class MovieExtrasApiController {

    private final MovieExtrasService extrasService;
    private final UserRepository userRepository;

    public MovieExtrasApiController(MovieExtrasService extrasService,
                                    UserRepository userRepository) {
        this.extrasService = extrasService;
        this.userRepository = userRepository;
    }

    @GetMapping("/trivia")
    @Operation(summary = "List approved trivia for a movie")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTrivia(@PathVariable Long movieId) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(extrasService.listApprovedTrivia(movieId)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/trivia")
    @Operation(summary = "Submit a trivia fact (starts unapproved)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitTrivia(
            @PathVariable Long movieId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String fact = body != null ? (String) body.get("fact") : null;
            MovieTrivia saved = extrasService.submitTrivia(movieId, user, fact);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", saved.getId());
            data.put("movieId", movieId);
            data.put("fact", saved.getFact());
            data.put("submittedByName", user.getName());
            data.put("approved", false);
            return ResponseEntity.ok(ApiResponse.ok(data,
                    "Trivia submitted. It appears on the movie page once approved."));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(401).body(ApiResponse.error(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return movieNotFoundOrBadRequest(e);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to submit trivia: " + e.getMessage()));
        }
    }

    @GetMapping("/quotes")
    @Operation(summary = "List approved quotes for a movie")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listQuotes(@PathVariable Long movieId) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(extrasService.listApprovedQuotes(movieId)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/quotes")
    @Operation(summary = "Submit a quote (starts unapproved)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitQuote(
            @PathVariable Long movieId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String quote = body != null ? (String) body.get("quote") : null;
            String character = body != null ? (String) body.get("character") : null;
            MovieQuote saved = extrasService.submitQuote(movieId, user, quote, character);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", saved.getId());
            data.put("movieId", movieId);
            data.put("quote", saved.getQuote());
            data.put("character", saved.getCharacter());
            data.put("submittedByName", user.getName());
            data.put("approved", false);
            return ResponseEntity.ok(ApiResponse.ok(data,
                    "Quote submitted. It appears on the movie page once approved."));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(401).body(ApiResponse.error(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return movieNotFoundOrBadRequest(e);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to submit quote: " + e.getMessage()));
        }
    }

    @GetMapping("/box-office")
    @Operation(summary = "Box office & awards strip for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBoxOffice(@PathVariable Long movieId) {
        try {
            Optional<Map<String, Object>> data = extrasService.getBoxOffice(movieId);
            if (data.isEmpty()) {
                return ResponseEntity.status(404)
                        .body(ApiResponse.error("No box office data for this movie"));
            }
            return ResponseEntity.ok(ApiResponse.ok(data.get()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
    }

    private ResponseEntity<ApiResponse<Map<String, Object>>> movieNotFoundOrBadRequest(IllegalArgumentException e) {
        if ("Movie not found".equals(e.getMessage())) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
        return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
