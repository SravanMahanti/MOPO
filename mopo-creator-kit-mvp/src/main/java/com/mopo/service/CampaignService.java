package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CampaignService {

    private final CampaignRepository campaignRepository;
    private final CampaignEntryRepository entryRepository;
    private final CampaignEntryActionRepository entryActionRepository;
    private final CampaignWinnerRepository winnerRepository;
    private final UserRepository userRepository;

    public CampaignService(CampaignRepository campaignRepository,
                           CampaignEntryRepository entryRepository,
                           CampaignEntryActionRepository entryActionRepository,
                           CampaignWinnerRepository winnerRepository,
                           UserRepository userRepository) {
        this.campaignRepository = campaignRepository;
        this.entryRepository = entryRepository;
        this.entryActionRepository = entryActionRepository;
        this.winnerRepository = winnerRepository;
        this.userRepository = userRepository;
    }

    // ──── Campaign CRUD (Studio side) ────

    @Transactional
    public Campaign createCampaign(Campaign campaign, List<EntryActionType> enabledActions) {
        Campaign saved = campaignRepository.save(campaign);

        if (enabledActions == null || enabledActions.isEmpty()) {
            enabledActions = List.of(EntryActionType.ONE_CLICK_ENTER);
        }
        for (EntryActionType actionType : enabledActions) {
            CampaignEntryAction action = new CampaignEntryAction(saved, actionType, actionType.getDefaultEntries());
            entryActionRepository.save(action);
        }

        return saved;
    }

    @Transactional
    public Campaign updateCampaign(Campaign campaign) {
        return campaignRepository.save(campaign);
    }

    public Optional<Campaign> findById(Long id) {
        return campaignRepository.findById(id);
    }

    public List<Campaign> getStudioCampaigns(Long userId) {
        return campaignRepository.findByCreatedByIdOrderByCreatedAtDesc(userId);
    }

    public List<Campaign> getLiveCampaigns() {
        return campaignRepository.findLiveCampaigns();
    }

    public List<Campaign> getAllPublicCampaigns() {
        return campaignRepository.findByStatusInOrderByStartDateDesc(
                List.of(CampaignStatus.ACTIVE, CampaignStatus.ENDED, CampaignStatus.WINNERS_SELECTED));
    }

    @Transactional
    public Campaign activateCampaign(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        campaign.setStatus(CampaignStatus.ACTIVE);
        if (campaign.getStartDate() == null) {
            campaign.setStartDate(LocalDateTime.now());
        }
        return campaignRepository.save(campaign);
    }

    @Transactional
    public Campaign endCampaign(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        campaign.setStatus(CampaignStatus.ENDED);
        if (campaign.getEndDate() == null) {
            campaign.setEndDate(LocalDateTime.now());
        }
        return campaignRepository.save(campaign);
    }

    // ──── Fan Participation ────

    @Transactional
    public CampaignEntry enterCampaign(Long campaignId, User user, EntryActionType actionType) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));

        if (!campaign.isLive()) {
            throw new IllegalStateException("Campaign is not currently accepting entries");
        }

        Optional<CampaignEntry> existing = entryRepository
                .findByCampaignIdAndUserIdAndActionType(campaignId, user.getId(), actionType);
        if (existing.isPresent()) {
            throw new IllegalStateException("You have already completed this action");
        }

        List<CampaignEntryAction> enabledActions = entryActionRepository.findByCampaignIdAndEnabledTrue(campaignId);
        CampaignEntryAction matchingAction = enabledActions.stream()
                .filter(a -> a.getActionType() == actionType)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This action is not available for this campaign"));

        CampaignEntry entry = new CampaignEntry(campaign, user, actionType, matchingAction.getEntriesAwarded());
        return entryRepository.save(entry);
    }

    public int getUserEntryCount(Long campaignId, Long userId) {
        return entryRepository.sumEntriesByCampaignAndUser(campaignId, userId);
    }

    public List<CampaignEntry> getUserEntries(Long campaignId, Long userId) {
        return entryRepository.findByCampaignIdAndUserId(campaignId, userId);
    }

    public boolean hasUserEntered(Long campaignId, Long userId) {
        return entryRepository.existsByCampaignIdAndUserId(campaignId, userId);
    }

    public Set<EntryActionType> getCompletedActions(Long campaignId, Long userId) {
        return entryRepository.findByCampaignIdAndUserId(campaignId, userId)
                .stream()
                .map(CampaignEntry::getActionType)
                .collect(Collectors.toSet());
    }

    // ──── Winner Selection ────

    @Transactional
    public List<CampaignWinner> selectWinners(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));

        if (winnerRepository.countByCampaignId(campaignId) > 0) {
            throw new IllegalStateException("Winners have already been selected");
        }

        List<Long> participantUserIds = entryRepository.findDistinctUserIdsByCampaignId(campaignId);
        if (participantUserIds.isEmpty()) {
            throw new IllegalStateException("No participants to select winners from");
        }

        int winnerCount = Math.min(
                campaign.getWinnerCount() != null ? campaign.getWinnerCount() : 1,
                participantUserIds.size());

        List<CampaignWinner> winners = new ArrayList<>();

        switch (campaign.getWinnerSelectionMethod()) {
            case MOST_ENTRIES -> {
                Map<Long, Integer> userEntries = new LinkedHashMap<>();
                for (Long uid : participantUserIds) {
                    userEntries.put(uid, entryRepository.sumEntriesByCampaignAndUser(campaignId, uid));
                }
                List<Map.Entry<Long, Integer>> sorted = userEntries.entrySet().stream()
                        .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                        .limit(winnerCount)
                        .toList();
                for (int i = 0; i < sorted.size(); i++) {
                    Map.Entry<Long, Integer> e = sorted.get(i);
                    User user = userRepository.findById(e.getKey()).orElse(null);
                    if (user != null) {
                        winners.add(new CampaignWinner(campaign, user, e.getValue(), i + 1));
                    }
                }
            }
            default -> {
                Collections.shuffle(participantUserIds);
                List<Long> selected = participantUserIds.subList(0, winnerCount);
                for (int i = 0; i < selected.size(); i++) {
                    User user = userRepository.findById(selected.get(i)).orElse(null);
                    if (user != null) {
                        int entries = entryRepository.sumEntriesByCampaignAndUser(campaignId, user.getId());
                        winners.add(new CampaignWinner(campaign, user, entries, i + 1));
                    }
                }
            }
        }

        winnerRepository.saveAll(winners);
        campaign.setStatus(CampaignStatus.WINNERS_SELECTED);
        campaignRepository.save(campaign);

        return winners;
    }

    public List<CampaignWinner> getWinners(Long campaignId) {
        return winnerRepository.findByCampaignIdOrderByRankAsc(campaignId);
    }

    public boolean isWinner(Long campaignId, Long userId) {
        return winnerRepository.existsByCampaignIdAndUserId(campaignId, userId);
    }

    // ──── Analytics (Studio side) ────

    public Map<String, Object> getCampaignAnalytics(Long campaignId) {
        Map<String, Object> analytics = new LinkedHashMap<>();

        long totalEntries = entryRepository.sumAllEntriesByCampaignId(campaignId);
        long uniqueParticipants = entryRepository.countDistinctUsersByCampaignId(campaignId);

        analytics.put("totalEntries", totalEntries);
        analytics.put("uniqueParticipants", uniqueParticipants);

        Map<String, Long> actionBreakdown = new LinkedHashMap<>();
        for (Object[] row : entryRepository.countEntriesByActionType(campaignId)) {
            actionBreakdown.put(((EntryActionType) row[0]).name(), (Long) row[1]);
        }
        analytics.put("actionBreakdown", actionBreakdown);

        long shareCount = actionBreakdown.entrySet().stream()
                .filter(e -> e.getKey().startsWith("SHARE_"))
                .mapToLong(Map.Entry::getValue)
                .sum();
        analytics.put("totalShares", shareCount);

        double viralCoefficient = uniqueParticipants > 0
                ? (double) shareCount / uniqueParticipants
                : 0.0;
        analytics.put("viralCoefficient", Math.round(viralCoefficient * 100.0) / 100.0);

        List<Map<String, Object>> dailyData = new ArrayList<>();
        for (Object[] row : entryRepository.countDailyParticipants(campaignId)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", row[0].toString());
            point.put("participants", row[1]);
            dailyData.add(point);
        }
        analytics.put("dailyParticipants", dailyData);

        // Top participants by total entries
        List<Long> participantIds = entryRepository.findDistinctUserIdsByCampaignId(campaignId);
        List<Map<String, Object>> topFans = participantIds.stream()
                .map(uid -> {
                    Map<String, Object> fan = new LinkedHashMap<>();
                    User user = userRepository.findById(uid).orElse(null);
                    fan.put("userId", uid);
                    fan.put("name", user != null ? user.getName() : "Unknown");
                    fan.put("entries", entryRepository.sumEntriesByCampaignAndUser(campaignId, uid));
                    return fan;
                })
                .sorted((a, b) -> Integer.compare((int) b.get("entries"), (int) a.get("entries")))
                .limit(10)
                .toList();
        analytics.put("topFans", topFans);

        return analytics;
    }

    public Map<String, Object> getStudioOverviewStats(Long userId) {
        Map<String, Object> stats = new LinkedHashMap<>();
        List<Campaign> campaigns = campaignRepository.findByCreatedByIdOrderByCreatedAtDesc(userId);
        stats.put("totalCampaigns", campaigns.size());

        long activeCampaigns = campaigns.stream().filter(Campaign::isLive).count();
        stats.put("activeCampaigns", activeCampaigns);

        long totalEntries = 0;
        long totalParticipants = 0;
        for (Campaign c : campaigns) {
            totalEntries += entryRepository.sumAllEntriesByCampaignId(c.getId());
            totalParticipants += entryRepository.countDistinctUsersByCampaignId(c.getId());
        }
        stats.put("totalEntries", totalEntries);
        stats.put("totalParticipants", totalParticipants);

        return stats;
    }

    public List<CampaignEntryAction> getEnabledActions(Long campaignId) {
        return entryActionRepository.findByCampaignIdAndEnabledTrue(campaignId);
    }

    // ──── User's Campaign Activity ────

    public List<Campaign> getUserEnteredCampaigns(Long userId) {
        List<CampaignEntry> entries = entryRepository.findAll().stream()
                .filter(e -> e.getUser().getId().equals(userId))
                .toList();
        return entries.stream()
                .map(CampaignEntry::getCampaign)
                .distinct()
                .sorted(Comparator.comparing(Campaign::getCreatedAt).reversed())
                .toList();
    }

    public String getCampaignTypeLabel(CampaignType type) {
        return switch (type) {
            case MEET_AND_GREET -> "Meet & Greet";
            case PREMIERE_TICKETS -> "Premiere Tickets";
            case SIGNED_MERCHANDISE -> "Signed Merchandise";
            case VIDEO_CALL_WITH_STAR -> "Video Call with Star";
            case EXCLUSIVE_SCREENING -> "Exclusive Screening";
            case FAN_EVENT -> "Fan Event";
            case EARLY_TRAILER_ACCESS -> "Early Trailer Access";
            case CUSTOM_PRIZE -> "Custom Prize";
        };
    }

    public String getWinnerSelectionMethodLabel(WinnerSelectionMethod method) {
        return switch (method) {
            case RANDOM_DRAW -> "Random Draw";
            case MOST_ENTRIES -> "Most Entries";
            case STUDIO_PICKS -> "Studio Picks";
        };
    }

    public String getActionTypeLabel(EntryActionType type) {
        return switch (type) {
            case ONE_CLICK_ENTER -> "Enter Campaign";
            case SHARE_WHATSAPP -> "Share on WhatsApp";
            case SHARE_INSTAGRAM -> "Share on Instagram";
            case SHARE_TWITTER -> "Share on Twitter/X";
            case REFER_FRIEND -> "Refer a Friend";
            case WRITE_REVIEW -> "Write a Review";
            case WATCH_TRAILER -> "Watch Trailer";
            case COMPLETE_QUIZ -> "Complete Quiz";
            case DAILY_CHECK_IN -> "Daily Check-in";
        };
    }

    public String getActionTypeIcon(EntryActionType type) {
        return switch (type) {
            case ONE_CLICK_ENTER -> "fas fa-hand-pointer";
            case SHARE_WHATSAPP -> "fab fa-whatsapp";
            case SHARE_INSTAGRAM -> "fab fa-instagram";
            case SHARE_TWITTER -> "fab fa-twitter";
            case REFER_FRIEND -> "fas fa-user-plus";
            case WRITE_REVIEW -> "fas fa-pen";
            case WATCH_TRAILER -> "fas fa-play-circle";
            case COMPLETE_QUIZ -> "fas fa-question-circle";
            case DAILY_CHECK_IN -> "fas fa-calendar-check";
        };
    }
}
