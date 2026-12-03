package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.AiFeature;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.AiUsageMeteringService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * Current user's AI usage against their monthly cap (Phase 2, Workstream 2).
 * Read-only; the billing page can show this next to the plan so a studio
 * sees how much AI budget it has left before it hits the 429.
 */
@RestController
@RequestMapping("/api/v1/ai-usage")
@Tag(name = "AI Usage", description = "Per-user AI metering and monthly caps")
public class AiUsageApiController {

    private final AiUsageMeteringService meteringService;
    private final UserRepository userRepository;

    public AiUsageApiController(AiUsageMeteringService meteringService, UserRepository userRepository) {
        this.meteringService = meteringService;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Operation(summary = "Current month's AI usage and cap for the authenticated user")
    public ResponseEntity<ApiResponse<AiUsageStatus>> getUsage(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
        }
        AiUsageMeteringService.MonthlyUsage usage = meteringService.getUsage(user);
        AiUsageStatus status = new AiUsageStatus();
        status.setTier(usage.tier().name());
        status.setMonthlyCap(usage.cap());
        status.setUsedThisMonth(usage.used());
        status.setRemaining(usage.remaining());
        status.setResetsAt(usage.resetsAt());
        status.setByFeature(usage.byFeature());
        return ResponseEntity.ok(ApiResponse.ok(status));
    }

    /** JSON view of {@link AiUsageMeteringService.MonthlyUsage}; cap/remaining are -1 when unlimited. */
    public static class AiUsageStatus {
        private String tier;
        private int monthlyCap;
        private long usedThisMonth;
        private long remaining;
        private LocalDate resetsAt;
        private Map<AiFeature, Long> byFeature;

        public String getTier() { return tier; }
        public void setTier(String tier) { this.tier = tier; }
        public int getMonthlyCap() { return monthlyCap; }
        public void setMonthlyCap(int monthlyCap) { this.monthlyCap = monthlyCap; }
        public long getUsedThisMonth() { return usedThisMonth; }
        public void setUsedThisMonth(long usedThisMonth) { this.usedThisMonth = usedThisMonth; }
        public long getRemaining() { return remaining; }
        public void setRemaining(long remaining) { this.remaining = remaining; }
        public LocalDate getResetsAt() { return resetsAt; }
        public void setResetsAt(LocalDate resetsAt) { this.resetsAt = resetsAt; }
        public Map<AiFeature, Long> getByFeature() { return byFeature; }
        public void setByFeature(Map<AiFeature, Long> byFeature) { this.byFeature = byFeature; }
    }
}
