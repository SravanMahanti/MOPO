package com.mopo.service;

import com.mopo.entity.AiFeature;
import com.mopo.entity.AiUsageRecord;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.repository.AiUsageRecordRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Per-user AI cost metering and monthly caps (Phase 2, Workstream 2).
 *
 * <p>One unit is one AI call: one supercut analysis, one valuation
 * calculation, one deal grade. Metering is call-count based, not token
 * based — the provider abstraction does not expose token counts.
 * "Per-tenant" here means per B2B user: this codebase has no separate
 * tenant entity, a studio user <i>is</i> the tenant
 * (see {@link TenantService}).</p>
 *
 * <p>Caps are monthly (calendar month, UTC) and are configured per
 * subscription tier — they are <b>not</b> a pricing model. The tiers and
 * their prices are unchanged (FREE $0 / STARTER $99 / PRO $299 /
 * ENTERPRISE); the caps below are abuse-control defaults Sravan can
 * retune in {@code application.properties} without a code change:</p>
 * <pre>
 *   FREE:       5 AI calls / month
 *   STARTER:   50 AI calls / month
 *   PRO:      500 AI calls / month
 *   ENTERPRISE: unlimited (-1)
 * </pre>
 * <p>When a user is at their cap, {@link #requireAllowance} throws
 * {@code 429 Too Many Requests} with the cap, the usage so far, and the
 * reset date — not a 402, because the user is not missing a tier feature
 * (a FREE user <i>may</i> use AI, just a little); they have exhausted a
 * rate-like budget for this month. The tier gate (402) still applies
 * separately where a feature is PRO-only, e.g. AI valuation.</p>
 *
 * <p>Only calls where a real AI provider responded are recorded
 * ({@link #recordUsage} is called by the feature code after a usable
 * provider response). Heuristic fallbacks record nothing.</p>
 */
@Service
public class AiUsageMeteringService {

    private final AiUsageRecordRepository usageRepository;
    private final TierGateService tierGateService;
    private final int freeCap;
    private final int starterCap;
    private final int proCap;
    private final int enterpriseCap;

    public AiUsageMeteringService(AiUsageRecordRepository usageRepository,
                                  TierGateService tierGateService,
                                  @Value("${mopo.ai.metering.monthly-cap.free:5}") int freeCap,
                                  @Value("${mopo.ai.metering.monthly-cap.starter:50}") int starterCap,
                                  @Value("${mopo.ai.metering.monthly-cap.pro:500}") int proCap,
                                  @Value("${mopo.ai.metering.monthly-cap.enterprise:-1}") int enterpriseCap) {
        this.usageRepository = usageRepository;
        this.tierGateService = tierGateService;
        this.freeCap = freeCap;
        this.starterCap = starterCap;
        this.proCap = proCap;
        this.enterpriseCap = enterpriseCap;
    }

    /** Monthly usage summary for a user: tier, cap, used, remaining, reset date, per-feature split. */
    public MonthlyUsage getUsage(User user) {
        SubscriptionTier tier = tierGateService.getEffectiveTier(user);
        int cap = capFor(tier);
        LocalDateTime monthStart = monthStartUtc();
        List<AiUsageRecord> rows = usageRepository.findByUserAndCreatedAtAfter(user, monthStart);
        long used = rows.stream().mapToLong(AiUsageRecord::getUnits).sum();
        Map<AiFeature, Long> byFeature = new EnumMap<>(AiFeature.class);
        for (AiUsageRecord row : rows) {
            byFeature.merge(row.getFeature(), (long) row.getUnits(), Long::sum);
        }
        long remaining = cap < 0 ? -1 : Math.max(0, cap - used);
        return new MonthlyUsage(tier, cap, used, remaining, resetDateUtc(), byFeature);
    }

    /**
     * Throws 429 when the user has exhausted this month's AI budget.
     * Call this <i>before</i> running the AI call; it costs nothing and
     * fails fast instead of spending provider budget and then reporting.
     */
    public void requireAllowance(User user, AiFeature feature) {
        MonthlyUsage usage = getUsage(user);
        if (usage.cap() >= 0 && usage.used() >= usage.cap()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Monthly AI usage cap reached for " + usage.tier() + " (" + usage.used()
                            + "/" + usage.cap() + " AI calls used; resets " + usage.resetsAt()
                            + "). Upgrade your plan for a higher cap.");
        }
    }

    /** Records one metered AI call. Call only after a real provider response. */
    public void recordUsage(User user, AiFeature feature, AiProviderService.AiTier aiTier) {
        String tierName = aiTier == null ? AiProviderService.AiTier.CHEAP.name() : aiTier.name();
        usageRepository.save(new AiUsageRecord(user, feature, tierName, 1));
    }

    /** Records one metered AI call at the default (CHEAP) tier. */
    public void recordUsage(User user, AiFeature feature) {
        recordUsage(user, feature, AiProviderService.AiTier.CHEAP);
    }

    /** The cap for a tier: -1 means unlimited. */
    public int capFor(SubscriptionTier tier) {
        return switch (tier) {
            case FREE -> freeCap;
            case STARTER -> starterCap;
            case PRO -> proCap;
            case ENTERPRISE -> enterpriseCap;
        };
    }

    /** Start of the current calendar month, UTC. */
    static LocalDateTime monthStartUtc() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return today.withDayOfMonth(1).atStartOfDay();
    }

    /** First day of next month, UTC — when the budget resets. */
    static LocalDate resetDateUtc() {
        return LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).plusMonths(1);
    }

    public record MonthlyUsage(SubscriptionTier tier, int cap, long used, long remaining,
                               LocalDate resetsAt, Map<AiFeature, Long> byFeature) {
    }
}
