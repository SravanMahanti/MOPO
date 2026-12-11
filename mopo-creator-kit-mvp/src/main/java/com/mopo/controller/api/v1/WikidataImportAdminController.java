package com.mopo.controller.api.v1;

import com.mopo.dto.WikidataFilm;
import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.WikidataCatalogImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

/**
 * Admin trigger for the Wikidata (CC0) context-tier catalog import.
 * Mirrors {@link AdminApiController}'s in-controller ADMIN check.
 * Defaults to dry-run: pass {@code ?dryRun=false} to actually write.
 * The request body is the film list produced by
 * scripts/wikidata_telugu_dry_run.py (its /tmp cache format).
 */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative operations (ADMIN role required)")
public class WikidataImportAdminController {

    private final WikidataCatalogImportService importService;
    private final UserRepository userRepository;

    public WikidataImportAdminController(WikidataCatalogImportService importService,
                                         UserRepository userRepository) {
        this.importService = importService;
        this.userRepository = userRepository;
    }

    @PostMapping("/wikidata-import")
    @Operation(summary = "Import Wikidata Telugu films into context tier (ADMIN only, dry-run by default)")
    public ResponseEntity<ApiResponse<WikidataCatalogImportService.ImportResult>> wikidataImport(
            @RequestBody List<WikidataFilm> films,
            @RequestParam(defaultValue = "true") boolean dryRun,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        WikidataCatalogImportService.ImportResult result =
                importService.importFilms(films, dryRun);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    private boolean isAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Optional<User> user = userRepository.findByEmail(authentication.getName());
        return user.isPresent() && user.get().getRole() == UserRole.ADMIN;
    }
}
