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
    private final QuizAnswerRepository quizAnswerRepository;

    public CampaignService(CampaignRepository campaignRepository,
                           CampaignEntryRepository entryRepository,
                           CampaignEntryActionRepository entryActionRepository,
                           CampaignWinnerRepository winnerRepository,
                           UserRepository userRepository,
                           QuizAnswerRepository quizAnswerRepository) {
        this.campaignRepository = campaignRepository;
        this.entryRepository = entryRepository;
        this.entryActionRepository = entryActionRepository;
        this.winnerRepository = winnerRepository;
        this.userRepository = userRepository;
        this.quizAnswerRepository = quizAnswerRepository;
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
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction matchingAction = validateActionEnabled(campaignId, actionType);

        if (!actionType.isRepeatable()) {
            if (entryRepository.existsByCampaignIdAndUserIdAndActionType(campaignId, user.getId(), actionType)) {
                throw new IllegalStateException("You have already completed this action");
            }
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, actionType, matchingAction.getEntriesAwarded());
        return entryRepository.save(entry);
    }

    @Transactional
    public CampaignEntry dailyCheckIn(Long campaignId, User user) {
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, EntryActionType.DAILY_CHECK_IN);
        LocalDate today = LocalDate.now();

        if (entryRepository.existsByCampaignIdAndUserIdAndActionTypeAndEntryDate(
                campaignId, user.getId(), EntryActionType.DAILY_CHECK_IN, today)) {
            throw new IllegalStateException("You have already checked in today. Come back tomorrow!");
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, EntryActionType.DAILY_CHECK_IN, action.getEntriesAwarded());
        entry.setEntryDate(today);
        return entryRepository.save(entry);
    }

    @Transactional
    public CampaignEntry shareOnPlatform(Long campaignId, User user, EntryActionType shareType) {
        if (shareType != EntryActionType.SHARE_WHATSAPP
                && shareType != EntryActionType.SHARE_INSTAGRAM
                && shareType != EntryActionType.SHARE_TWITTER) {
            throw new IllegalArgumentException("Invalid share action type");
        }

        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, shareType);

        if (entryRepository.existsByCampaignIdAndUserIdAndActionType(campaignId, user.getId(), shareType)) {
            throw new IllegalStateException("You have already shared on this platform");
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, shareType, action.getEntriesAwarded());
        return entryRepository.save(entry);
    }

    public String generateReferralCode(Long campaignId, Long userId) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("mopo:" + campaignId + ":" + userId).getBytes());
    }

    public Map<String, Long> parseReferralCode(String code) {
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(code));
            String[] parts = decoded.split(":");
            if (parts.length == 3 && "mopo".equals(parts[0])) {
                return Map.of("campaignId", Long.parseLong(parts[1]), "userId", Long.parseLong(parts[2]));
            }
        } catch (Exception ignored) {}
        return null;
    }

    @Transactional
    public CampaignEntry processReferral(Long campaignId, User referrer, User referredUser) {
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, EntryActionType.REFER_FRIEND);

        if (referrer.getId().equals(referredUser.getId())) {
            throw new IllegalStateException("You cannot refer yourself");
        }

        if (entryRepository.existsByCampaignIdAndUserIdAndActionTypeAndReferredUserId(
                campaignId, referrer.getId(), EntryActionType.REFER_FRIEND, referredUser.getId())) {
            throw new IllegalStateException("You have already earned a referral for this user");
        }

        CampaignEntry entry = new CampaignEntry(campaign, referrer, EntryActionType.REFER_FRIEND, action.getEntriesAwarded());
        entry.setReferralCode(generateReferralCode(campaignId, referrer.getId()));
        entry.setReferredUser(referredUser);
        return entryRepository.save(entry);
    }

    @Transactional
    public CampaignEntry enterViaReview(Long campaignId, User user) {
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, EntryActionType.WRITE_REVIEW);

        if (entryRepository.existsByCampaignIdAndUserIdAndActionType(
                campaignId, user.getId(), EntryActionType.WRITE_REVIEW)) {
            throw new IllegalStateException("You have already earned entries for writing a review");
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, EntryActionType.WRITE_REVIEW, action.getEntriesAwarded());
        return entryRepository.save(entry);
    }

    @Transactional
    public CampaignEntry watchTrailer(Long campaignId, User user) {
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, EntryActionType.WATCH_TRAILER);

        if (entryRepository.existsByCampaignIdAndUserIdAndActionType(
                campaignId, user.getId(), EntryActionType.WATCH_TRAILER)) {
            throw new IllegalStateException("You have already earned entries for watching the trailer");
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, EntryActionType.WATCH_TRAILER, action.getEntriesAwarded());
        return entryRepository.save(entry);
    }

    @Transactional
    public CampaignEntry submitFanArt(Long campaignId, User user, String submissionUrl, String submissionText) {
        return submitFanArt(campaignId, user, submissionUrl, submissionText, null, null, null);
    }

    /**
     * P2b: fan-art / UGC submission, now also accepting a video link
     * (Instagram Reel / YouTube Short). The video stays on its platform;
     * MOPO stores only the link. At least one of URL, text, or video link
     * is required; a video link must be a YouTube or Instagram URL.
     */
    @Transactional
    public CampaignEntry submitFanArt(Long campaignId, User user, String submissionUrl,
                                      String submissionText, String videoUrl,
                                      String platform, String hashtag) {
        Campaign campaign = validateLiveCampaign(campaignId);
        CampaignEntryAction action = validateActionEnabled(campaignId, EntryActionType.SUBMIT_FAN_ART);

        boolean hasUrl = submissionUrl != null && !submissionUrl.isBlank();
        boolean hasText = submissionText != null && !submissionText.isBlank();
        boolean hasVideo = videoUrl != null && !videoUrl.isBlank();
        if (!hasUrl && !hasText && !hasVideo) {
            throw new IllegalArgumentException("Please provide a URL, description, or video link for your submission");
        }
        if (hasVideo && !isVideoLink(videoUrl)) {
            throw new IllegalArgumentException("Video link must be a YouTube or Instagram link");
        }

        CampaignEntry entry = new CampaignEntry(campaign, user, EntryActionType.SUBMIT_FAN_ART, action.getEntriesAwarded());
        entry.setSubmissionUrl(submissionUrl);
        entry.setSubmissionText(submissionText);
        entry.setVideoUrl(hasVideo ? videoUrl.trim() : null);
        entry.setPlatform(platform != null && !platform.isBlank() ? platform.trim() : null);
        entry.setHashtag(hashtag != null && !hashtag.isBlank() ? hashtag.trim() : null);
        return entryRepository.save(entry);
    }

    /** YouTube (youtube.com / youtu.be) or Instagram link only — no other hosts. */
    static boolean isVideoLink(String url) {
        try {
            String host = new java.net.URI(url.trim()).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("youtube.com") || host.endsWith(".youtube.com")
                    || host.equals("youtu.be")
                    || host.equals("instagram.com") || host.endsWith(".instagram.com");
        } catch (Exception e) {
            return false;
        }
    }

    private Campaign validateLiveCampaign(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        if (!campaign.isLive()) {
            throw new IllegalStateException("Campaign is not currently accepting entries");
        }
        return campaign;
    }

    private CampaignEntryAction validateActionEnabled(Long campaignId, EntryActionType actionType) {
        return entryActionRepository.findByCampaignIdAndEnabledTrue(campaignId).stream()
                .filter(a -> a.getActionType() == actionType)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This action is not available for this campaign"));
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
        List<CampaignEntry> entries = entryRepository.findByCampaignIdAndUserId(campaignId, userId);
        Set<EntryActionType> completed = entries.stream()
                .map(CampaignEntry::getActionType)
                .collect(Collectors.toSet());
        // Daily check-in is only "completed" if done today
        if (completed.contains(EntryActionType.DAILY_CHECK_IN)) {
            boolean checkedInToday = entries.stream()
                    .anyMatch(e -> e.getActionType() == EntryActionType.DAILY_CHECK_IN
                            && LocalDate.now().equals(e.getEntryDate()));
            if (!checkedInToday) {
                completed.remove(EntryActionType.DAILY_CHECK_IN);
            }
        }
        return completed;
    }

    public long getDailyCheckInCount(Long campaignId, Long userId) {
        return entryRepository.countDailyCheckIns(campaignId, userId);
    }

    public long getReferralCount(Long campaignId, Long userId) {
        return entryRepository.countReferrals(campaignId, userId);
    }

    public long getFanArtCount(Long campaignId, Long userId) {
        return entryRepository.countFanArtSubmissions(campaignId, userId);
    }

    public List<CampaignEntry> getFanArtSubmissions(Long campaignId) {
        return entryRepository.findByCampaignIdAndActionType(campaignId, EntryActionType.SUBMIT_FAN_ART);
    }

    public String getShareUrl(Long campaignId, String baseUrl) {
        return baseUrl + "/b2c/campaigns/" + campaignId;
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
            case HIGHEST_SCORE -> {
                // P2b: top quiz scorers win; ties break by total entries,
                // then by user id for determinism. Users who never took
                // the quiz score 0 and rank below anyone who did.
                List<Long> ranked = participantUserIds.stream()
                        .sorted(Comparator
                                .comparingLong((Long uid) -> quizAnswerRepository
                                        .sumPointsByCampaignAndUser(campaignId, uid)).reversed()
                                .thenComparing(Comparator
                                        .comparingInt((Long uid) -> entryRepository
                                                .sumEntriesByCampaignAndUser(campaignId, uid)).reversed())
                                .thenComparingLong(uid -> uid))
                        .limit(winnerCount)
                        .toList();
                for (int i = 0; i < ranked.size(); i++) {
                    User user = userRepository.findById(ranked.get(i)).orElse(null);
                    if (user != null) {
                        int entries = entryRepository.sumEntriesByCampaignAndUser(campaignId, user.getId());
                        winners.add(new CampaignWinner(campaign, user, entries, i + 1));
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
        return type != null ? switch (type) {
            case MEET_AND_GREET -> "Meet & Greet";
            case PREMIERE_TICKETS -> "Premiere Tickets";
            case SIGNED_MERCHANDISE -> "Signed Merch";
            case VIDEO_CALL_WITH_STAR -> "Video Call with Star";
            case EXCLUSIVE_SCREENING -> "Exclusive Screening";
            case FAN_EVENT -> "Fan Event";
            case EARLY_TRAILER_ACCESS -> "Early Trailer Access";
            case CUSTOM_PRIZE -> "Custom Prize";
        } : "";
    }

    public String getCampaignTypeDescription(CampaignType type) {
        return type != null ? type.getDescription() : "";
    }

    public String getCampaignTypeExample(CampaignType type) {
        return type != null ? type.getExample() : "";
    }

    public String getWinnerSelectionMethodLabel(WinnerSelectionMethod method) {
        return switch (method) {
            case RANDOM_DRAW -> "Random Draw";
            case MOST_ENTRIES -> "Most Entries";
            case STUDIO_PICKS -> "Studio Picks";
            case HIGHEST_SCORE -> "Highest Quiz Score";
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
            case SUBMIT_FAN_ART -> "Submit Fan Art / UGC";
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
            case SUBMIT_FAN_ART -> "fas fa-paint-brush";
        };
    }

    public String getActionTypeDescription(EntryActionType type) {
        return switch (type) {
            case ONE_CLICK_ENTER -> "One click to enter the campaign";
            case SHARE_WHATSAPP -> "Share this campaign on WhatsApp";
            case SHARE_INSTAGRAM -> "Share this campaign on Instagram";
            case SHARE_TWITTER -> "Tweet about this campaign";
            case REFER_FRIEND -> "Invite friends to join — earn entries for each signup";
            case WRITE_REVIEW -> "Write a review for the campaign movie";
            case WATCH_TRAILER -> "Watch the full movie trailer";
            case COMPLETE_QUIZ -> "Answer quiz questions correctly";
            case DAILY_CHECK_IN -> "Check in daily for bonus entries";
            case SUBMIT_FAN_ART -> "Submit fan art, video reactions, or creative content";
        };
    }
}
